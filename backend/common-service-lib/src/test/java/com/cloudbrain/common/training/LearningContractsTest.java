package com.cloudbrain.common.training;

import com.cloudbrain.common.training.LearningContracts.*;
import com.cloudbrain.common.training.TutorContracts.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class LearningContractsTest {
    final ReasoningRequest request=new ReasoningRequest(3,List.of(new ReviewSource("S1","STUDENT","初步","考虑感染"),
            new ReviewSource("S3","STUDENT","最终","感染仍需验证，因为白细胞异常没有特异性。"),new ReviewSource("L0","CASE","检验","白细胞12.5")));
    @Test void acceptsLiteralEvidenceAndChangesWithoutTreatingConfirmationAsCorrectness() {
        var doc=new ReasoningDocument(List.of(new EvidenceLink("感染",new ReviewQuote("S3","感染仍需验证"),new ReviewQuote("L0","白细胞12.5"),"UNCERTAIN")),
                List.of(new JudgmentChange(new ReviewQuote("S1","考虑感染"),new ReviewQuote("S3","感染仍需验证"),List.of(new ReviewQuote("L0","白细胞12.5")),"UNCERTAIN","白细胞异常没有特异性")));
        assertThat(LearningContracts.valid(doc,request,true)).isTrue();
        assertThat(LearningContracts.valid(doc,new ReasoningRequest(1,request.sources()),false)).isFalse();
    }
    @Test void generatedChangesCannotInventReasonsButStudentsCanExplicitlyAddTheirOwnExplanation() {
        var doc=new ReasoningDocument(List.of(),List.of(new JudgmentChange(new ReviewQuote("S1","考虑感染"),new ReviewQuote("S3","感染仍需验证"),List.of(),"UNCERTAIN","我重新检查了判断依据")));
        assertThat(LearningContracts.valid(doc,request,true)).isFalse();
        assertThat(LearningContracts.valid(doc,request,false)).isTrue();
    }
    @Test void rejectsTeacherInputsUnknownRelationsUnquotedDiagnosisAndMalformedDocuments() {
        assertThat(LearningContracts.valid(new ReasoningDocument(List.of(),List.of()),new ReasoningRequest(3,List.of(new ReviewSource("T1","TEACHER","答案","感染"))),true)).isFalse();
        for(String relation:List.of("CORRECT","SCORE_100")) assertThat(LearningContracts.valid(new ReasoningDocument(List.of(new EvidenceLink("感染",new ReviewQuote("S1","考虑感染"),new ReviewQuote("L0","白细胞12.5"),relation)),List.of()),request,false)).isFalse();
        assertThat(LearningContracts.valid(new ReasoningDocument(null,List.of()),request,false)).isFalse();
        assertThat(LearningContracts.valid(new ReasoningDocument(List.of(new EvidenceLink("肿瘤",new ReviewQuote("S1","考虑感染"),new ReviewQuote("L0","白细胞12.5"),"SUPPORTS")),List.of()),request,false)).isFalse();
    }
}
