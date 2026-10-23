package com.cloudbrain.common.lab;

import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.time.LocalDateTime;
import java.util.List;
import static com.cloudbrain.common.lab.LabContracts.*;
import static org.assertj.core.api.Assertions.*;

class LabRulesTest {
    Sampling sample(int day,String unitTiming,String method){return new Sampling(LocalDateTime.of(2026,1,day,9,0),"report","blood",unitTiming,method,true);}
    Metric metric(String code,String raw,String unit,boolean reviewed){return new Metric("row",code,code,"NUMERIC",raw,unit,"3–10","3","10","","DOCTOR",List.of(),reviewed,"");}
    @ParameterizedTest @EnumSource(LabProfile.class) void allProfilesRequireReviewAndNoInventedRanges(LabProfile p){
        var i=p.indicators().get(0);
        Metric m=new Metric("row",i.code(),i.name(),i.valueType(),"5","","","","","","DOCTOR",List.of(),false,"");
        Data data=new Data(sample(1,"FASTING","known"),List.of(m),"","","");
        assertThatThrownBy(()->LabRules.validate(data,p,true)).isInstanceOf(BusinessException.class);
        assertThat(LabRules.flag(m)).isEqualTo("UNKNOWN");
    }
    @Test void exactDecimalsAndComparators(){
        assertThat(LabRules.exact("0.01")).isEqualByComparingTo("0.01");
        for(String value:List.of("<0.01",">100","++","阳性","1e3","NaN"))assertThat(LabRules.exact(value)).isNull();
        assertThat(LabRules.flag(metric("WBC","12.01","10^9/L",true))).isEqualTo("HIGH");
        assertThat(LabRules.flag(metric("WBC","<3","10^9/L",true))).isEqualTo("UNKNOWN");
        assertThat(LabRules.flag(metric("WBC","12","10^9/L",false))).isEqualTo("UNKNOWN");
    }
    @Test void deterministicDeltaDoesNotRound(){
        var d=LabRules.difference("CBC",sample(1,"UNKNOWN","M"),sample(2,"UNKNOWN","M"),metric("WBC","4.10","10^9/L",true),metric("WBC","4.13","10^9/L",true),"1:row","2:row");
        assertThat(d.delta()).isEqualTo("0.03");assertThat(d.status()).isEqualTo("COMPARABLE");
    }
    @Test void unitsSamplingAndMethodsGateComparison(){
        var a=metric("GLU","5.1","mmol/L",true);var b=metric("GLU","5.9","mmol/L",true);
        assertThat(LabRules.difference("GLUCOSE",sample(1,"FASTING","M"),sample(2,"RANDOM","M"),a,b,"1:r","2:r").status()).isEqualTo("INCOMPATIBLE");
        assertThat(LabRules.difference("GLUCOSE",sample(1,"FASTING","M"),sample(2,"FASTING","M"),a,metric("GLU","106","mg/dL",true),"1:r","2:r").status()).isEqualTo("INCOMPATIBLE");
        var limited=LabRules.difference("GLUCOSE",sample(1,"FASTING",""),sample(2,"FASTING","M"),a,b,"1:r","2:r");
        assertThat(limited.status()).isEqualTo("LIMITED");assertThat(limited.delta()).isNull();
        var unknown=new Sampling(null,"","blood","FASTING","M",true);
        assertThat(LabRules.difference("GLUCOSE",unknown,sample(2,"FASTING","M"),a,b,"1:r","2:r").status()).isEqualTo("INCOMPATIBLE");
    }
    @Test void duplicateMappingAndWrongProfileRejected(){
        Metric m=metric("WBC","5","10^9/L",true);
        assertThatThrownBy(()->LabRules.validate(new Data(sample(1,"UNKNOWN","M"),List.of(m,m),"","",""),LabProfile.CBC,true)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->LabRules.validate(new Data(sample(1,"UNKNOWN","M"),List.of(m),"","",""),LabProfile.RENAL_FUNCTION,true)).isInstanceOf(BusinessException.class);
    }
    @Test void unconfiguredProfileAllowsManualMetricsButRejectsMappedCodes(){
        Metric manual=new Metric("manual","","手工结果","QUALITATIVE","阳性","","","","","","DOCTOR",List.of(),true,"");
        assertThatCode(()->LabRules.validate(new Data(sample(1,"UNKNOWN","M"),List.of(manual),"","",""),null,false)).doesNotThrowAnyException();
        assertThatThrownBy(()->LabRules.validate(new Data(sample(1,"UNKNOWN","M"),List.of(metric("WBC","5","10^9/L",true)),"","",""),null,false)).isInstanceOf(BusinessException.class);
    }
    @Test void draftAllowsIncompleteSamplingAndEmptyMetricButConfirmationDoesNot(){
        Metric empty=new Metric("new-row","","","NUMERIC","","","","","","","DOCTOR",List.of(),false,"");
        Data draft=new Data(new Sampling(LocalDateTime.of(2026,1,1,9,0),"","blood","UNKNOWN","",true),List.of(empty),"","","");
        assertThatCode(()->LabRules.validate(draft,LabProfile.CBC,false)).doesNotThrowAnyException();
        assertThatThrownBy(()->LabRules.validate(draft,LabProfile.CBC,true)).isInstanceOf(BusinessException.class);
    }
    @Test void qualitativeNeverGetsNumericalDelta(){
        Metric m=new Metric("r","PROTEIN","尿蛋白","QUALITATIVE","+","","阴性","","","+","DOCTOR",List.of(),true,"");
        var d=LabRules.difference("URINALYSIS",sample(1,"UNKNOWN","M"),sample(2,"UNKNOWN","M"),m,m,"1:r","2:r");
        assertThat(d.delta()).isNull();assertThat(LabRules.flag(m)).isEqualTo("UNKNOWN");
    }
    @Test void manualMetricsOnlyCalculateWithMatchingConditions(){
        Metric a=new Metric("a","","CRP","NUMERIC","5.10","mg/L","","","","","DOCTOR",List.of(),true,"");
        Metric b=new Metric("b","","crp","NUMERIC","5.13","mg/L","","","","","DOCTOR",List.of(),true,"");
        Sampling first=sample(1,"UNKNOWN","method"),second=sample(2,"UNKNOWN","method");
        assertThat(LabRules.difference("UNSTRUCTURED",first,second,a,b,"1:a","2:b").delta()).isEqualTo("0.03");
        Metric differentUnit=new Metric("b","","crp","NUMERIC","5.13","g/L","","","","","DOCTOR",List.of(),true,"");
        assertThat(LabRules.difference("UNSTRUCTURED",first,second,a,differentUnit,"1:a","2:b").delta()).isNull();
        Sampling otherSpecimen=new Sampling(second.collectedAt(),second.dateSource(),"serum",second.timing(),second.method(),true);
        assertThat(LabRules.difference("UNSTRUCTURED",first,otherSpecimen,a,b,"1:a","2:b").status()).isEqualTo("INCOMPATIBLE");
        Sampling otherMethod=new Sampling(second.collectedAt(),second.dateSource(),second.sampleType(),second.timing(),"other",true);
        assertThat(LabRules.difference("UNSTRUCTURED",first,otherMethod,a,b,"1:a","2:b").status()).isEqualTo("LIMITED");
        Metric qualitative=new Metric("q","","CRP","QUALITATIVE","阳性","","","","","","DOCTOR",List.of(),true,"");
        assertThat(LabRules.difference("UNSTRUCTURED",first,second,qualitative,qualitative,"1:q","2:q").delta()).isNull();
    }
}
