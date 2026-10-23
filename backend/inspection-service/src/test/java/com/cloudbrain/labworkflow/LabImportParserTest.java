package com.cloudbrain.labworkflow;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.lab.LabProfile;
import org.apache.commons.csv.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
class LabImportParserTest {
    final LabImportParser parser=new LabImportParser();
    static Map<String,String> row(LabProfile p){var i=p.indicators().get(0);Map<String,String> r=new LinkedHashMap<>();LabImportParser.HEADERS.forEach(k->r.put(k,""));r.putAll(Map.of("patientId","2","orderNo","LAB1","profile",p.name(),"sourceSystem","SYNTHETIC","reportId","r1","reportVersion","1","specimenId","s1","sampleType","blood","reviewStatus","REVIEWED","reviewedAt","2026-01-01 12:00:00"));r.putAll(Map.of("collectedAt","2026-01-01 09:00:00","timing","UNKNOWN","sourceCode",i.code(),"name",i.name(),"valueType",i.valueType(),"rawValue",i.valueType().equals("NUMERIC")?"<0.010":"弱阳性++","unit",i.valueType().equals("NUMERIC")?"10^9/L":""));return r;}
    static byte[] csv(List<Map<String,String>> rows)throws Exception{StringWriter out=new StringWriter();try(CSVPrinter p=new CSVPrinter(out,CSVFormat.RFC4180)){p.printRecord(LabImportParser.HEADERS);for(var r:rows)p.printRecord(LabImportParser.HEADERS.stream().map(r::get).toList());}return out.toString().getBytes(StandardCharsets.UTF_8);}
    @ParameterizedTest @EnumSource(LabProfile.class) void templatesAndBothFormatsRetainExactValues(LabProfile p)throws Exception{
        var row=row(p);var parsed=parser.parse("report.csv",csv(List.of(row)),2L,"LAB1",p);assertThat(LabImportParser.blocked(parsed)).isFalse();assertThat(parsed.rows().get(0).values().get("rawValue")).isEqualTo(row.get("rawValue"));assertThat(parsed.rows().get(0).suggestedCode()).isEqualTo(row.get("sourceCode"));
        try(var book=new XSSFWorkbook(new ByteArrayInputStream(parser.template(p,"xlsx")));var out=new ByteArrayOutputStream()){
            var sheet=book.getSheetAt(0);for(int i=sheet.getLastRowNum();i>1;i--)sheet.removeRow(sheet.getRow(i));
            for(int c=0;c<LabImportParser.HEADERS.size();c++)sheet.getRow(1).getCell(c).setCellValue(row.get(LabImportParser.HEADERS.get(c)));book.write(out);
            var x=parser.parse("report.xlsx",out.toByteArray(),2L,"LAB1",p);assertThat(x.rows()).isEqualTo(parsed.rows());assertThat(LabImportParser.blocked(x)).isFalse();
        }
        assertThat(parser.template(p,"csv")).startsWith((byte)0xef,(byte)0xbb,(byte)0xbf);
    }
    @Test void conflictsUnreviewedAndMissingIdentityBlockButMissingTimeDoesNotInventOne()throws Exception{
        var r=row(LabProfile.CBC);r.put("patientId","3");r.put("reviewStatus","WITHDRAWN");var second=new LinkedHashMap<>(r);second.put("specimenId","other");
        var p=parser.parse("a.csv",csv(List.of(r,second)),2L,"LAB1",LabProfile.CBC);assertThat(p.issues()).extracting(LabImportContracts.Issue::field).contains("patientId","reviewStatus","specimenId");assertThat(LabImportParser.blocked(p)).isTrue();
        r=row(LabProfile.CBC);r.put("collectedAt","");p=parser.parse("a.csv",csv(List.of(r)),2L,"LAB1",LabProfile.CBC);assertThat(LabImportParser.blocked(p)).isFalse();assertThat(p.metadata().get("collectedAt")).isEmpty();
    }
    @Test void unknownCodeStaysUnmappedAndNoNameMatching()throws Exception{var r=row(LabProfile.CBC);r.put("sourceCode","vendorWBC");var p=parser.parse("a.csv",csv(List.of(r)),2L,"LAB1",LabProfile.CBC);assertThat(p.rows().get(0).suggestedCode()).isEmpty();}
    @Test void limitsCorruptionEncodingAndFormulasRejected()throws Exception{
        assertThatThrownBy(()->parser.parse("a.csv",new byte[10*1024*1024+1],2L,"LAB1",LabProfile.CBC)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->parser.parse("a.xls",new byte[]{1},2L,"LAB1",LabProfile.CBC)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->parser.parse("a.xlsx",new byte[]{1},2L,"LAB1",LabProfile.CBC)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->parser.parse("a.csv",new byte[]{(byte)0xff},2L,"LAB1",LabProfile.CBC)).isInstanceOf(BusinessException.class);
        byte[] tooMany=csv(Collections.nCopies(201,row(LabProfile.CBC)));assertThatThrownBy(()->parser.parse("a.csv",tooMany,2L,"LAB1",LabProfile.CBC)).isInstanceOf(BusinessException.class);
        try(var book=new XSSFWorkbook(new ByteArrayInputStream(parser.template(LabProfile.GLUCOSE,"xlsx")));var out=new ByteArrayOutputStream()){book.getSheetAt(0).getRow(1).getCell(0).setCellFormula("1+1");book.write(out);assertThatThrownBy(()->parser.parse("a.xlsx",out.toByteArray(),2L,"LAB1",LabProfile.GLUCOSE)).isInstanceOf(BusinessException.class).hasMessageContaining("公式");}
    }
}
