package com.cloudbrain.labworkflow;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.lab.*;
import org.apache.commons.csv.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.time.*;
import java.util.*;
import static com.cloudbrain.labworkflow.LabImportContracts.*;
import static com.cloudbrain.common.lab.LabRules.text;

@Component
public class LabImportParser {
    public static final List<String> META=List.of("patientId","orderNo","profile","sourceSystem","reportId","reportVersion","specimenId","sampleType","collectedAt","timing","method","reviewStatus","reviewedAt");
    public static final List<String> METRIC=List.of("sourceCode","name","valueType","rawValue","unit","referenceText","reportedFlag");
    public static final List<String> HEADERS;
    static {List<String> h=new ArrayList<>(META);h.addAll(METRIC);HEADERS=List.copyOf(h);}
    public Parsed parse(String filename,byte[] bytes,Long patientId,String orderNo,LabProfile profile){
        if(bytes.length==0||bytes.length>10*1024*1024)throw new BusinessException("导入文件须为1字节至10MB");
        String extension=filename.toLowerCase(Locale.ROOT);List<List<String>> cells;
        try{if(extension.endsWith(".csv"))cells=csv(bytes);else if(extension.endsWith(".xlsx"))cells=xlsx(bytes);else throw new BusinessException("仅支持.xlsx和UTF-8 .csv，不支持.xls或宏文件");}
        catch(BusinessException e){throw e;}catch(Exception e){throw new BusinessException("文件损坏或格式无效，请使用下载的模板；CSV须为UTF-8编码");}
        if(cells.size()<2||cells.size()>201)throw new BusinessException("文件须包含1–200条指标");
        if(!cells.get(0).equals(HEADERS))throw new BusinessException("表头或顺序与标准模板不一致，请下载模板后填写");
        List<Issue> issues=new ArrayList<>();List<LabImportContracts.Row> rows=new ArrayList<>();Map<String,String> metadata=new LinkedHashMap<>();
        for(int i=1;i<cells.size();i++){
            var values=cells.get(i);int row=i+1;if(values.size()!=HEADERS.size())throw new BusinessException("第"+row+"行列数不正确");
            Map<String,String> item=new LinkedHashMap<>();for(int c=0;c<HEADERS.size();c++){String value=values.get(c);if(value.length()>500)throw new BusinessException("第"+row+"行字段超过500字");item.put(HEADERS.get(c),value);}
            if(i==1)META.forEach(k->metadata.put(k,item.get(k)));
            for(String k:META)if(!Objects.equals(metadata.get(k),item.get(k)))issues.add(new Issue(row,k,"ERROR","同一文件必须属于同一患者、订单、报告及采样批次"));
            List<Issue> ri=new ArrayList<>();String code=text(item.get("sourceCode")),type=item.get("valueType"),suggested=profile.contains(code)?code:"";
            if(text(item.get("name")).isEmpty())ri.add(new Issue(row,"name","ERROR","指标名称必填"));
            if(!Set.of("NUMERIC","QUALITATIVE").contains(type))ri.add(new Issue(row,"valueType","ERROR","结果类型须为NUMERIC或QUALITATIVE"));
            if(text(item.get("rawValue")).isEmpty())ri.add(new Issue(row,"rawValue","WARNING","结果缺失，导入后需说明原因并核对"));
            if(suggested.isEmpty())ri.add(new Issue(row,"sourceCode","WARNING","未找到明确代码映射，请指定标准指标或选择自定义"));
            else {String expected=profile.indicators().stream().filter(v->v.code().equals(suggested)).findFirst().orElseThrow().valueType();if(!expected.equals(type))ri.add(new Issue(row,"valueType","WARNING","来源类型与目录不同，须更正文件或保留为自定义"));}
            if(text(item.get("referenceText")).isEmpty())ri.add(new Issue(row,"referenceText","WARNING","未提供参考范围，不补默认值"));
            rows.add(new LabImportContracts.Row(row,item,suggested,ri));
        }
        for(String k:List.of("patientId","orderNo","profile","sourceSystem","reportId","reportVersion","specimenId","sampleType","reviewStatus","reviewedAt"))if(text(metadata.get(k)).isEmpty())issues.add(new Issue(0,k,"ERROR",k+" 为必填字段"));
        if(!String.valueOf(patientId).equals(metadata.get("patientId")))issues.add(new Issue(0,"patientId","ERROR","患者ID与当前订单不一致"));
        if(!orderNo.equals(metadata.get("orderNo")))issues.add(new Issue(0,"orderNo","ERROR","申请单号与当前订单不一致"));
        if(!profile.name().equals(metadata.get("profile")))issues.add(new Issue(0,"profile","ERROR","检验类型与当前订单不一致"));
        if(!"REVIEWED".equals(metadata.get("reviewStatus")))issues.add(new Issue(0,"reviewStatus","ERROR","仅可导入已审核（REVIEWED）报告；未审核、未知或撤回报告不接收"));
        try{if(Long.parseLong(metadata.get("reportVersion"))<1)throw new IllegalArgumentException();}catch(Exception e){issues.add(new Issue(0,"reportVersion","ERROR","来源版本必须是正整数"));}
        for(String k:List.of("collectedAt","reviewedAt")){
            if(text(metadata.get(k)).isEmpty()){if(k.equals("collectedAt"))issues.add(new Issue(0,k,"WARNING","采样时间缺失，不进入精确趋势及AI前后比较"));continue;}
            try{LocalDateTime time=parseTime(metadata.get(k));if(time.isAfter(LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusMinutes(5)))throw new IllegalArgumentException();}catch(Exception e){issues.add(new Issue(0,k,"ERROR","时间须为北京时间YYYY-MM-DD HH:mm:ss，且不晚于当前时间"));}
        }
        if(profile==LabProfile.GLUCOSE){if(!Set.of("UNKNOWN","FASTING","RANDOM","POSTPRANDIAL_2H","OGTT_0H","OGTT_1H","OGTT_2H").contains(metadata.get("timing")))issues.add(new Issue(0,"timing","ERROR","血糖采样条件无效"));else if("UNKNOWN".equals(metadata.get("timing")))issues.add(new Issue(0,"timing","WARNING","血糖采样条件未知，不能进行前后变化分析"));}
        for(String k:List.of("sampleType","timing","method"))if(metadata.get(k).length()>200)issues.add(new Issue(0,k,"ERROR","采样字段最多200字"));
        try{if(!text(metadata.get("collectedAt")).isEmpty()&&!text(metadata.get("reviewedAt")).isEmpty()&&parseTime(metadata.get("reviewedAt")).isBefore(parseTime(metadata.get("collectedAt"))))issues.add(new Issue(0,"reviewedAt","ERROR","审核时间不能早于采样时间"));}catch(Exception ignored){}
        return new Parsed(metadata,rows,issues);
    }
    public static LocalDateTime parseTime(String v){return text(v).isEmpty()?null:LocalDateTime.parse(v.replace(' ','T'));}
    public static boolean blocked(Parsed p){return p.issues().stream().anyMatch(i->i.severity().equals("ERROR"))||p.rows().stream().flatMap(r->r.issues().stream()).anyMatch(i->i.severity().equals("ERROR"));}
    private List<List<String>> csv(byte[] bytes)throws Exception{
        String value=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();if(value.startsWith("\uFEFF"))value=value.substring(1);
        List<List<String>> result=new ArrayList<>();try(CSVParser parser=CSVFormat.RFC4180.builder().setIgnoreEmptyLines(true).get().parse(new StringReader(value))){for(CSVRecord r:parser){if(result.size()>=201)throw new BusinessException("最多200条指标");if(r.size()!=HEADERS.size())throw new BusinessException("CSV列数与模板不一致");result.add(r.toList());}}return result;
    }
    private List<List<String>> xlsx(byte[] bytes)throws Exception{
        try(XSSFWorkbook book=new XSSFWorkbook(new ByteArrayInputStream(bytes))){
            if(book.isMacroEnabled()||book.getNumberOfSheets()!=1||!book.getExternalLinksTable().isEmpty())throw new BusinessException("须为单工作表.xlsx，不支持宏或外部链接");
            Sheet sheet=book.getSheetAt(0);if(sheet.getLastRowNum()>200)throw new BusinessException("最多200条指标，请删除多余行");
            List<List<String>> result=new ArrayList<>();DataFormatter format=new DataFormatter(Locale.ROOT);
            for(int i=0;i<=sheet.getLastRowNum();i++){org.apache.poi.ss.usermodel.Row r=sheet.getRow(i);if(r==null)throw new BusinessException("不能包含空白行");if(r.getLastCellNum()>HEADERS.size())throw new BusinessException("存在模板外的额外列");List<String> line=new ArrayList<>();
                for(int c=0;c<HEADERS.size();c++){Cell cell=r.getCell(c);if(cell!=null&&(cell.getCellType()==CellType.FORMULA||cell.getCellType()==CellType.ERROR))throw new BusinessException("不支持公式或错误单元格，请转换为原始结果文本");line.add(cell==null?"":format.formatCellValue(cell));}result.add(line);
            }return result;
        }
    }
    public byte[] template(LabProfile profile,String format){
        List<List<String>> data=new ArrayList<>();data.add(HEADERS);
        for(var indicator:profile.indicators()){Map<String,String> row=new HashMap<>();row.put("profile",profile.name());row.put("reportVersion","1");row.put("timing","UNKNOWN");row.put("sourceCode",indicator.code());row.put("name",indicator.name());row.put("valueType",indicator.valueType());data.add(HEADERS.stream().map(k->row.getOrDefault(k,"")).toList());}
        try{if("csv".equals(format)){StringWriter out=new StringWriter();out.write('\uFEFF');try(CSVPrinter printer=new CSVPrinter(out,CSVFormat.RFC4180)){for(var row:data)printer.printRecord(row);}return out.toString().getBytes(StandardCharsets.UTF_8);}
            if(!"xlsx".equals(format))throw new BusinessException("模板格式只能是xlsx或csv");
            try(XSSFWorkbook book=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()){Sheet sheet=book.createSheet("Lab");CellStyle style=book.createCellStyle();style.setDataFormat(book.createDataFormat().getFormat("@"));for(int i=0;i<data.size();i++){var row=sheet.createRow(i);for(int j=0;j<HEADERS.size();j++){var cell=row.createCell(j,CellType.STRING);cell.setCellValue(data.get(i).get(j));cell.setCellStyle(style);sheet.setColumnWidth(j,22*256);}}sheet.createFreezePane(0,1);book.write(out);return out.toByteArray();}
        }catch(BusinessException e){throw e;}catch(Exception e){throw new BusinessException("模板生成失败");}
    }
}
