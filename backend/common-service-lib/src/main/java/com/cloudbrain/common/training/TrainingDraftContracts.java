package com.cloudbrain.common.training;

import java.util.List;

/**
 * Contracts for the AI first-pass used when a confirmed patient visit is turned into a training case.
 * The inspection service builds the snapshot; ai-service never receives patient, visit, order or media ids.
 */
public final class TrainingDraftContracts {
    private TrainingDraftContracts() {}

    /** snapshot is a server-built, privacy-scanned JSON summary and is treated as untrusted model input. */
    public record Request(String caseType, String profile, String title, String snapshot) {}

    /** A question/answer pair that a doctor must check before it becomes student-visible content. */
    public record Question(String id, String category, String prompt, String answer, boolean key, List<String> after) {
        public Question {
            after = after == null ? List.of() : List.copyOf(after);
        }
    }

    /** One catalog item judgment. code must be an option code from the snapshot. */
    public record OrderItem(String code, String level, String reason) {}

    /** One lab metric judgment. index must match a metric in the snapshot. */
    public record LabItem(int index, String expected, String note) {}

    /** AI output is a proposal only. Applying it still clears privacy confirmation and advances the case revision. */
    public record Result(String suggestedTitle, String scenario, String impression, String note,
                         List<Question> questions, int difficulty, List<String> difficultyReasons,
                         List<String> reviewChecklist, boolean modelUsed, List<OrderItem> orders, String orderNote,
                         List<LabItem> labs) {
        public Result(String suggestedTitle, String scenario, String impression, String note,
                      List<Question> questions, int difficulty, List<String> difficultyReasons,
                      List<String> reviewChecklist, boolean modelUsed) {
            this(suggestedTitle, scenario, impression, note, questions, difficulty, difficultyReasons, reviewChecklist, modelUsed, List.of(), null, List.of());
        }
        public Result(String suggestedTitle, String scenario, String impression, String note,
                      List<Question> questions, int difficulty, List<String> difficultyReasons,
                      List<String> reviewChecklist, boolean modelUsed, List<OrderItem> orders, String orderNote) {
            this(suggestedTitle, scenario, impression, note, questions, difficulty, difficultyReasons, reviewChecklist, modelUsed, orders, orderNote, List.of());
        }
        public Result {
            questions = questions == null ? List.of() : List.copyOf(questions);
            difficultyReasons = difficultyReasons == null ? List.of() : List.copyOf(difficultyReasons);
            reviewChecklist = reviewChecklist == null ? List.of() : List.copyOf(reviewChecklist);
            orders = orders == null ? List.of() : List.copyOf(orders);
            labs = labs == null ? List.of() : List.copyOf(labs);
        }
    }

    /** The inspection service accepts only the exact draft returned by its own AI call. */
    public record ApplyRequest(Result draft) {}
}
