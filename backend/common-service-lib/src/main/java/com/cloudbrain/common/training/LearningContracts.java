package com.cloudbrain.common.training;

import com.cloudbrain.common.training.TutorContracts.*;
import java.util.*;

/** Source references describe written work; confirmation is not a medical verdict. */
public final class LearningContracts {
    private LearningContracts() {}
    public static final String RULE_VERSION = "learning-v1";
    public static final Set<String> RELATIONS = Set.of("SUPPORTS", "AGAINST", "UNCERTAIN");
    public static final Set<String> DECISIONS = Set.of("KEEP", "ADJUST", "UNCERTAIN");
    public record EvidenceLink(String diagnosis, ReviewQuote statement, ReviewQuote evidence, String relation) {}
    public record JudgmentChange(ReviewQuote initial, ReviewQuote current, List<ReviewQuote> evidence, String decision, String reason) {}
    public record ReasoningDocument(List<EvidenceLink> links, List<JudgmentChange> changes) {}
    public record ReasoningRequest(int stageNo, List<ReviewSource> sources) {}

    public static boolean valid(ReasoningDocument document, ReasoningRequest request, boolean generated) {
        if(document == null || request == null || !Set.of(1,3).contains(request.stageNo())
                || document.links() == null || document.changes() == null
                || document.links().size() > 24 || document.changes().size() > 12
                || request.stageNo() == 1 && !document.changes().isEmpty()) return false;
        Map<String,ReviewSource> sources = new HashMap<>();
        if(request.sources() == null) return false;
        for(ReviewSource source : request.sources()) {
            if(source == null || source.id() == null || source.text() == null
                    || !Set.of("CASE","STUDENT").contains(source.kind()) || sources.put(source.id(),source) != null) return false;
        }
        for(EvidenceLink link : document.links()) {
            if(link == null || !text(link.diagnosis(),100) || !RELATIONS.contains(Objects.toString(link.relation(),""))
                    || !quote(link.statement(),sources,"STUDENT") || !quote(link.evidence(),sources,"CASE")
                    || !link.statement().text().contains(link.diagnosis())) return false;
        }
        for(JudgmentChange change : document.changes()) {
            if(change == null || !DECISIONS.contains(Objects.toString(change.decision(),""))
                    || !quote(change.initial(),sources,"STUDENT") || !"S1".equals(change.initial().sourceId())
                    || !quote(change.current(),sources,"STUDENT") || !"S3".equals(change.current().sourceId())
                    || change.evidence() == null || change.evidence().size() > 8 || !text(change.reason(),400)
                    || change.evidence().stream().anyMatch(q -> !quote(q,sources,"CASE"))) return false;
            if(generated && !sources.get("S3").text().contains(change.reason())) return false;
        }
        return true;
    }
    private static boolean quote(ReviewQuote quote, Map<String,ReviewSource> sources, String kind) {
        ReviewSource source = quote == null ? null : sources.get(quote.sourceId());
        return source != null && kind.equals(source.kind()) && text(quote.text(),1000) && source.text().contains(quote.text());
    }
    private static boolean text(String value,int max) { return value != null && !value.isBlank() && value.length() <= max; }
}
