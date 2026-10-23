package com.cloudbrain.common.examai;

import java.util.List;
import com.cloudbrain.common.examai.ExamAiContracts.*;

/** Case evidence is never a patient fact or a guideline. Images contain actual deidentified pixels. */
public final class LesionContracts {
    private LesionContracts() {}
    public record CaseEvidence(String evidenceId, String caseId, String historicalLesionId,
            String evidenceType, String source, String version, String excerpt, String roiImage) {}
    public record LocationEvidence(String anatomy, int count, List<String> caseIds, List<String> evidenceIds) {}
    public record Comparison(String lesionId, String confirmedDescription, String fullImage,
            String roiImage, List<CaseEvidence> cases, List<LocationEvidence> positionPrior) {
        public Comparison(String lesionId, String confirmedDescription, String fullImage,
                          String roiImage, List<CaseEvidence> cases) {
            this(lesionId,confirmedDescription,fullImage,roiImage,cases,List.of());
        }
    }
    public record ReportInput(ReportRequest facts, String indexVersion, List<Comparison> comparisons) {}
    public record ComparisonOutput(String text,List<Citation> citations) {}
}
