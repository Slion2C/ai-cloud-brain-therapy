package com.cloudbrain.common.training;

import java.util.List;

/**
 * Training AI tutor. inspection-service builds every request from frozen case data and the student's own answers;
 * requests never carry patient or student identifiers. The model never decides a score.
 */
public final class TutorContracts {
    private TutorContracts() {}

    // free-text consult: the model only maps the student's words to one of the teacher's preset questions (answers are not sent)
    public record MatchQuestion(String id, String category, String prompt) {}
    public record MatchRequest(String chiefComplaint, List<MatchQuestion> questions, String text) {}
    /** id is null when nothing matches; the caller still checks it against the preset ids. */
    public record MatchResult(String id) {}

    // post-submit explanation: only wrong or missed items are sent. ref is a server label such as "F2", "Q:q3", "L4", "O:LAB:7".
    public record Item(String ref, String kind, String detail) {}
    public record ExplainRequest(String caseType, String title, String stage, String context, List<Item> items, String teacherNote) {}
    public record ItemNote(String ref, String text) {}
    /** A teaching document the explanation drew on; reviewStatus is the knowledge-ledger state. */
    public record Reference(String title, String source, String version, String reviewStatus) {}
    public record ExplainResult(String overview, List<ItemNote> items, List<String> takeaways, List<Reference> references) {
        public ExplainResult(String overview, List<ItemNote> items, List<String> takeaways) { this(overview, items, takeaways, List.of()); }
        public ExplainResult {
            references = references == null ? List.of() : List.copyOf(references);
        }
    }
    public record Turn(String question, String answer) {}
    public record FollowUpRequest(ExplainRequest context, String explanation, List<Turn> history, String question) {}
    public record FollowUpResult(String answer) {}

    // study report: stats is a server-built JSON summary; the model only writes prose around it
    public record ReportRequest(String stats) {}
    public record Weakness(String title, String text) {}
    public record ReportResult(String summary, List<Weakness> weaknesses, List<String> suggestions) {}
}
