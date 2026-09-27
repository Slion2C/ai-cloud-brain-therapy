package com.cloudbrain.common.examai;

import java.util.List;

/** Shared wire contracts. Images are carried only on the authenticated internal analysis call. */
public final class ExamAiContracts {
    private ExamAiContracts() {}
    public record Selection(Long attachmentId, List<Integer> pages, String purpose, String view, String organ) {}
    public record Source(String ref, Long attachmentId, int page, String purpose, String view, String organ) {}
    public record ImageInput(Source source, String dataUrl, String extractedText) {}
    public record Coordinates(Double x, Double y, Double z) {}
    public record Lesion3d(String lesionId, String organ, String side, String positionLabel,
                           Coordinates coordinates, String measurementText, String doctorNote,
                           String source, String status) {}
    public record Finding(String structure, String status, String description, String measurement,
                          String origin, List<String> sourceRefs, String limitation, Lesion3d lesion3d) {
        public Finding(String structure, String status, String description, String measurement,
                       String origin, List<String> sourceRefs, String limitation) {
            this(structure, status, description, measurement, origin, sourceRefs, limitation, null);
        }
    }
    public record AnalysisRequest(String profile, String clinicalContext, String scope, List<ImageInput> images) {}
    public record AnalysisResult(List<Finding> findings, List<String> qualityIssues, List<String> missingInformation) {}
    public record Citation(Long chunkId, String title, String source, String version, String excerpt, String docType,
                           String evidenceId, String historicalCaseId, String historicalLesionId, String evidenceType) {
        public Citation(Long chunkId,String title,String source,String version,String excerpt) {
            this(chunkId,title,source,version,excerpt,"GUIDELINE",null,null,null,null);
        }
        public Citation(Long chunkId,String title,String source,String version,String excerpt,String docType) {
            this(chunkId,title,source,version,excerpt,docType,null,null,null,null);
        }
    }
    public record ReportRequest(String profile, String clinicalContext, String scope, List<Finding> findings,
                                List<String> limitations) {}
    public record ReportResult(String findings, String impression, String recommendations, String limitations,
                               List<Citation> citations, String ragStatus) {}
}
