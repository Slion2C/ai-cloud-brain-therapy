package com.cloudbrain.common.lab;

import com.cloudbrain.common.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static com.cloudbrain.common.lab.LabContracts.*;

public final class LabRules {
    private LabRules() {}
    public static String text(String value){return Objects.toString(value,"").strip();}
    public static BigDecimal exact(String raw){try{return text(raw).matches("[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)")?new BigDecimal(text(raw)):null;}catch(Exception e){return null;}}
    public static void validate(Data data,LabProfile profile,boolean confirm){
        if(data==null||data.sampling()==null||data.metrics()==null||data.metrics().size()>200)throw new BusinessException("检验资料无效，每次最多200项指标");
        Sampling s=data.sampling();
        if(profile==LabProfile.GLUCOSE&&!Set.of("","UNKNOWN","FASTING","RANDOM","POSTPRANDIAL_2H","OGTT_0H","OGTT_1H","OGTT_2H").contains(text(s.timing())))throw new BusinessException("血糖采样条件无效");
        if(s.collectedAt()!=null&&s.collectedAt().isAfter(LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).plusMinutes(5)))throw new BusinessException("采样时间不能晚于当前时间（北京时间）");
        if(confirm&&(!s.patientVerified()||text(s.sampleType()).isEmpty()))throw new BusinessException("请核对患者身份与标本类型");
        if(confirm&&s.collectedAt()!=null&&text(s.dateSource()).isEmpty())throw new BusinessException("请记录采样时间来源");
        for(String v:List.of(text(s.dateSource()),text(s.sampleType()),text(s.timing()),text(s.method())))if(v.length()>200)throw new BusinessException("采样条件字段最多200字");
        if(text(data.summary()).length()>16000||text(data.interpretation()).length()>16000||text(data.verificationNote()).length()>2000)throw new BusinessException("报告或核对说明过长");
        Set<String> ids=new HashSet<>(),codes=new HashSet<>();
        for(Metric m:data.metrics()){
            if(m==null||text(m.id()).isEmpty()||m.id().length()>100||!ids.add(m.id())||(confirm&&text(m.name()).isEmpty()))throw new BusinessException("指标名称、唯一标识不能为空或重复");
            if(!text(m.code()).isEmpty()&&(profile==null||!profile.contains(m.code())||!codes.add(m.code())))throw new BusinessException("标准指标不属于本项目或重复，请核对映射");
            if(profile!=null&&!text(m.code()).isEmpty()&&profile.indicators().stream().anyMatch(i->i.code().equals(m.code())&&!i.valueType().equals(m.valueType())))throw new BusinessException("标准指标的数据类型不匹配，请更正或保存为自定义指标");
            if(!Set.of("NUMERIC","QUALITATIVE").contains(text(m.valueType()))||!Set.of("DOCTOR","REPORT","LIS_IMPORT").contains(text(m.origin())))throw new BusinessException("指标类型或来源无效");
            boolean imported="LIS_IMPORT".equals(m.origin());
            if(m.refs()==null||m.refs().size()>24||(!"DOCTOR".equals(m.origin())&&m.refs().isEmpty())||m.refs().stream().anyMatch(r->r==null||!r.matches(imported?"lis:[1-9][0-9]*:[1-9][0-9]*":"[1-9][0-9]*:[1-9][0-9]*")))throw new BusinessException("指标报告来源无效");
            for(String v:List.of(text(m.code()),text(m.lower()),text(m.upper()),text(m.name()),text(m.rawValue()),text(m.unit()),text(m.referenceText()),text(m.reportedFlag()),text(m.unreadableReason())))if(v.length()>500)throw new BusinessException("单项字段最多500字");
            BigDecimal low=exact(m.lower()),high=exact(m.upper());
            if((!text(m.lower()).isEmpty()&&low==null)||(!text(m.upper()).isEmpty()&&high==null)||(low!=null&&high!=null&&low.compareTo(high)>0))throw new BusinessException("参考范围数值或顺序无效");
            if(confirm&&(!m.reviewed()||(text(m.rawValue()).isEmpty()&&text(m.unreadableReason()).isEmpty())))throw new BusinessException("请逐项核对，缺失结果须说明原因");
        }
        if(confirm&&data.metrics().isEmpty()&&(text(data.summary()).isEmpty()||text(data.interpretation()).isEmpty()))throw new BusinessException("无结构化指标时请填写完整手工报告");
    }
    public static String flag(Metric m){
        if(!m.reviewed()||!"NUMERIC".equals(m.valueType())||text(m.unit()).isEmpty()||text(m.referenceText()).isEmpty())return "UNKNOWN";
        BigDecimal value=exact(m.rawValue()),low=exact(m.lower()),high=exact(m.upper());
        if(value==null||low==null||high==null||low.compareTo(high)>0||text(m.referenceText()).matches(".*[<>≤≥].*"))return "UNKNOWN";
        if(low!=null&&value.compareTo(low)<0)return "LOW";
        if(high!=null&&value.compareTo(high)>0)return "HIGH";
        return "WITHIN_RANGE";
    }
    public static Difference difference(String profile,Sampling a,Sampling b,Metric x,Metric y,String before,String after){
        String limitation="";
        if(a.collectedAt()==null||b.collectedAt()==null||!a.collectedAt().isBefore(b.collectedAt()))limitation="采样时间未知或先后顺序无效";
        else if(!a.patientVerified()||!b.patientVerified()||!x.reviewed()||!y.reviewed())limitation="资料尚未核对";
        else if(!manualProfile(profile)&&(text(x.code()).isEmpty()||!Objects.equals(x.code(),y.code())||!LabProfile.require(profile).contains(x.code())))limitation="标准指标不同或未映射";
        else if(manualProfile(profile)&&!text(x.name()).equalsIgnoreCase(text(y.name())))limitation="指标名称不同或未映射";
        else if(text(a.sampleType()).isEmpty()||!text(a.sampleType()).equals(text(b.sampleType())))limitation="标本类型不同或未知";
        else if(!text(x.unit()).equals(text(y.unit()))||("NUMERIC".equals(x.valueType())&&text(x.unit()).isEmpty()))limitation="单位不同或未提供，未自动换算";
        else if(!Objects.equals(x.valueType(),y.valueType()))limitation="结果类型不同";
        else if("GLUCOSE".equals(profile)&&(Set.of("","UNKNOWN").contains(text(a.timing()))||!text(a.timing()).equals(text(b.timing()))))limitation="血糖采样条件不同或未知";
        else if(text(x.rawValue()).isEmpty()||text(y.rawValue()).isEmpty())limitation="结果缺失";
        if(!limitation.isEmpty())return new Difference(x.code(),x.name(),x,y,null,"INCOMPATIBLE",limitation,before,after);
        String status="COMPARABLE";
        if(text(a.method()).isEmpty()||text(b.method()).isEmpty()||!text(a.method()).equals(text(b.method()))){status="LIMITED";limitation="检测方法未知或不同，仅并列核对，不推断医学变化";}
        BigDecimal p=exact(x.rawValue()),c=exact(y.rawValue());
        String delta="COMPARABLE".equals(status)&&"NUMERIC".equals(x.valueType())&&p!=null&&c!=null?c.subtract(p).stripTrailingZeros().toPlainString():null;
        if(delta==null&&"NUMERIC".equals(x.valueType())&&limitation.isEmpty())limitation="包含比较符或非精确数值，不计算差值";
        if(!"NUMERIC".equals(x.valueType())&&limitation.isEmpty())limitation="定性结果仅并列核对，不计算差值";
        return new Difference(x.code(),x.name(),x,y,delta,status,limitation.isEmpty()?"数值变化不代表病情改善或恶化":limitation,before,after);
    }
    private static boolean manualProfile(String profile){return text(profile).isEmpty()||"UNSTRUCTURED".equals(profile);}
}
