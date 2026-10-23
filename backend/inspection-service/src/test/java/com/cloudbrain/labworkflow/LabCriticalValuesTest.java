package com.cloudbrain.labworkflow;

import com.cloudbrain.common.lab.LabContracts.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

/** Thresholds come from the rule table only; values are compared in the rule's unit and never converted. */
class LabCriticalValuesTest {
    static Metric m(String code,String name,String value,String unit,boolean reviewed){
        return new Metric(code+name,code,name,"NUMERIC",value,unit,"","","","","DOCTOR",List.of(),reviewed,"");
    }
    static Data data(Metric... ms){return new Data(new Sampling(null,"","blood","UNKNOWN","",true),List.of(ms),"","s","i");}
    // Example thresholds for the test only; real values are entered by the lab department.
    final List<LabCriticalValues.Rule> rules=List.of(
            new LabCriticalValues.Rule(1,"CBC","WBC",null,"10^9/L",new BigDecimal("1.0"),new BigDecimal("30"),null,null,null),
            new LabCriticalValues.Rule(2,"GLUCOSE","GLU",null,"mmol/L",new BigDecimal("2.8"),new BigDecimal("25"),18,null,null),
            new LabCriticalValues.Rule(3,null,null,"血钾","mmol/L",new BigDecimal("2.5"),new BigDecimal("6.5"),null,null,null),
            new LabCriticalValues.Rule(4,"CBC","HGB",null,"g/L",new BigDecimal("50"),null,null,null,"女"));

    @Test void boundariesCountAsCritical(){
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("WBC","白细胞","1.0","10^9/L",true)),40,"男"))
                .extracting(LabCriticalValues.Hit::direction,LabCriticalValues.Hit::threshold).containsExactly(tuple("LOW","≤1"));
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("WBC","白细胞","30","10^9/L",true)),40,"男"))
                .extracting(LabCriticalValues.Hit::direction).containsExactly("HIGH");
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("WBC","白细胞","1.1","10^9/L",true),m("WBC","白细胞","29.9","10^9/L",true)),40,"男")).isEmpty();
    }
    @Test void unitMismatchUnreviewedAndNonNumericAreSkipped(){
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("WBC","白细胞","0.5","/μL",true)),40,"男")).isEmpty();
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("WBC","白细胞","0.5","10^9/L",false)),40,"男")).isEmpty();
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("WBC","白细胞","<0.5","10^9/L",true)),40,"男")).isEmpty();
        Metric text=new Metric("x","WBC","白细胞","QUALITATIVE","0.5","10^9/L","","","","","DOCTOR",List.of(),true,"");
        assertThat(LabCriticalValues.match(rules,"CBC",data(text),40,"男")).isEmpty();
    }
    @Test void profileAgeAndGenderLimitTheRule(){
        // GLU rule belongs to the glucose profile and applies from 18 years.
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("GLU","血糖","30","mmol/L",true)),40,"男")).isEmpty();
        assertThat(LabCriticalValues.match(rules,"GLUCOSE",data(m("GLU","血糖","30","mmol/L",true)),10,"男")).isEmpty();
        assertThat(LabCriticalValues.match(rules,"GLUCOSE",data(m("GLU","血糖","30","mmol/L",true)),40,"男")).hasSize(1);
        // Unknown age or gender still applies the rule: a needless call beats a missed value.
        assertThat(LabCriticalValues.match(rules,"GLUCOSE",data(m("GLU","血糖","30","mmol/L",true)),null,null)).hasSize(1);
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("HGB","血红蛋白","45","g/L",true)),30,"男")).isEmpty();
        assertThat(LabCriticalValues.match(rules,"CBC",data(m("HGB","血红蛋白","45","g/L",true)),30,"女")).hasSize(1);
    }
    @Test void nameRulesMatchUnmappedManualMetricsInAnyProfile(){
        List<LabCriticalValues.Hit> hits=LabCriticalValues.match(rules,"UNSTRUCTURED",data(m("","血钾","6.8","mmol/L",true)),60,"女");
        assertThat(hits).singleElement().satisfies(h->{
            assertThat(h.ruleId()).isEqualTo(3);
            assertThat(h.text()).isEqualTo("血钾 6.8 mmol/L（≥6.5）");
        });
    }
    @Test void noRulesMeansNoCriticalValues(){
        assertThat(LabCriticalValues.match(List.of(),"CBC",data(m("WBC","白细胞","0.1","10^9/L",true)),40,"男")).isEmpty();
    }
}
