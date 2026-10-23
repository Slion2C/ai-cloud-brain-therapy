package com.cloudbrain.common.lab;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.examai.ExamAiContracts.ImageInput;
import com.cloudbrain.common.examai.ExamAiContracts.Citation;
import java.time.LocalDateTime;
import java.util.List;

public final class LabContracts {
    private LabContracts() {}
    public record Sampling(LocalDateTime collectedAt,String dateSource,String sampleType,String timing,String method,boolean patientVerified) {}
    public record Metric(String id,String code,String name,String valueType,String rawValue,String unit,String referenceText,
        String lower,String upper,String reportedFlag,String origin,List<String> refs,boolean reviewed,String unreadableReason) {}
    public record Data(Sampling sampling,List<Metric> metrics,String verificationNote,String summary,String interpretation) {}
    public record AnalysisRequest(String profile,String patientContext,List<ImageInput> images) {}
    public record Analysis(List<Metric> metrics,List<String> warnings,String sampleTimeText,String sampleTypeText,String patientLabel) {}
    public record ReportRequest(String profile,Data data,String clinicalContext) {}
    public record Report(String summary,String interpretation,String recommendations,String limitations,List<Long> citationIds,List<Citation> citations,String retrievalStatus,
                         AiEvidenceSummary evidenceSummary) {
        public Report(String summary,String interpretation,String recommendations,String limitations,List<Long> citationIds,List<Citation> citations,String retrievalStatus) {
            this(summary, interpretation, recommendations, limitations, citationIds, citations, retrievalStatus, null);
        }
    }
    public record Difference(String code,String name,Metric previous,Metric current,String delta,String status,String limitation,String previousRef,String currentRef) {}
    public record ComparisonRequest(String profile,Sampling previousSampling,Sampling currentSampling,List<Difference> differences) {}
    public record Change(String code,String summary,String limitation,String previousRef,String currentRef) {}
    public record Comparison(List<Change> changes) {}
}
