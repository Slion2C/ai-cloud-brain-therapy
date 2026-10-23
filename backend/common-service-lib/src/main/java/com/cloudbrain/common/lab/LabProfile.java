package com.cloudbrain.common.lab;

import com.cloudbrain.common.BusinessException;
import java.util.*;

public enum LabProfile {
    CBC("血常规", "区分白细胞分类百分比与绝对计数，不按名称相似合并；不由单项异常推断感染病原或血液病。",
        "WBC:白细胞:NUMERIC,NEUT_ABS:中性粒细胞绝对值:NUMERIC,NEUT_PCT:中性粒细胞百分比:NUMERIC,LYMPH_ABS:淋巴细胞绝对值:NUMERIC,LYMPH_PCT:淋巴细胞百分比:NUMERIC,RBC:红细胞:NUMERIC,HGB:血红蛋白:NUMERIC,HCT:红细胞压积:NUMERIC,MCV:平均红细胞体积:NUMERIC,MCH:平均红细胞血红蛋白量:NUMERIC,MCHC:平均红细胞血红蛋白浓度:NUMERIC,PLT:血小板:NUMERIC"),
    URINALYSIS("尿常规", "区分试纸、镜检、定性与定量。/HPF、/μL不换算；阴性、弱阳性、阳性保留原文，不映射连续数值。",
        "PROTEIN:尿蛋白:QUALITATIVE,GLUCOSE:尿糖:QUALITATIVE,OCCULT_BLOOD:尿潜血:QUALITATIVE,LEUKOCYTE:尿白细胞试纸:QUALITATIVE,NITRITE:亚硝酸盐:QUALITATIVE,SG:尿比重:NUMERIC,PH:尿pH:NUMERIC,WBC_MICRO:尿白细胞镜检:NUMERIC,RBC_MICRO:尿红细胞镜检:NUMERIC"),
    LIVER_FUNCTION("肝功能", "区分总胆红素和直接胆红素；不自动推断肝炎病因。仅使用报告或医生确认的适用参考范围。",
        "ALT:丙氨酸氨基转移酶:NUMERIC,AST:天门冬氨酸氨基转移酶:NUMERIC,TBIL:总胆红素:NUMERIC,DBIL:直接胆红素:NUMERIC,ALB:白蛋白:NUMERIC,TP:总蛋白:NUMERIC,ALP:碱性磷酸酶:NUMERIC,GGT:γ谷氨酰转移酶:NUMERIC"),
    RENAL_FUNCTION("肾功能", "尿素和尿素氮分开记录，不自动换算。不自行计算eGFR或判断慢性肾病分期，报告已有eGFR须注明来源。",
        "CREA:肌酐:NUMERIC,UREA:尿素:NUMERIC,BUN:尿素氮:NUMERIC,UA:尿酸:NUMERIC,EGFR:报告eGFR:NUMERIC"),
    GLUCOSE("血糖", "区分空腹、随机、餐后及OGTT各时间点，采样条件未知不比较。单次数值不自动形成糖尿病确诊。",
        "GLU:血糖:NUMERIC");

    public record Indicator(String code,String name,String valueType,List<String> aliases) {}
    private final String label,rules,definitions;
    LabProfile(String label,String rules,String definitions){this.label=label;this.rules=rules;this.definitions=definitions;}
    public String label(){return label;}
    public String rules(){return rules;}
    public String scene(){return "LAB_"+name();}
    public List<Indicator> indicators(){return Arrays.stream(definitions.split(",")).map(v->{String[] f=v.split(":");List<String> aliases=new ArrayList<>(List.of(f[0],f[1]));aliases.addAll(switch(f[0]){
        case "WBC" -> List.of("白细胞计数"); case "NEUT_ABS" -> List.of("NEUT#","NEU#"); case "NEUT_PCT" -> List.of("NEUT%","NEU%");
        case "LYMPH_ABS" -> List.of("LYM#","LYMPH#"); case "LYMPH_PCT" -> List.of("LYM%","LYMPH%");
        case "HGB" -> List.of("Hb","血红蛋白浓度"); case "PLT" -> List.of("血小板计数");
        case "ALT" -> List.of("谷丙转氨酶","GPT"); case "AST" -> List.of("谷草转氨酶","GOT");
        case "CREA" -> List.of("Cr","SCr"); case "EGFR" -> List.of("估算肾小球滤过率");
        case "PROTEIN" -> List.of("PRO","尿蛋白试纸"); case "OCCULT_BLOOD" -> List.of("BLD","尿隐血");
        case "NITRITE" -> List.of("NIT"); case "LEUKOCYTE" -> List.of("LEU","白细胞酯酶");
        case "GLU" -> List.of("葡萄糖","血葡萄糖"); default -> List.of();
    });return new Indicator(f[0],f[1],f[2],aliases);}).toList();}
    public boolean contains(String code){return indicators().stream().anyMatch(i->i.code().equals(code));}
    public static LabProfile require(String code){try{return valueOf(code);}catch(Exception e){throw new BusinessException("此检验项目未配置五类检验类型");}}
}
