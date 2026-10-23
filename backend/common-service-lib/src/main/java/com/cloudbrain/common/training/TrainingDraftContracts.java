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

    /** AI output is a proposal only. Applying it still clears privacy confirmation and advances the case revision. */
    public record Result(String suggestedTitle, String scenario, String impression, String note,
                         List<Question> questions, int difficulty, List<String> difficultyReasons,
                         List<String> reviewChecklist, boolean modelUsed) {
        public Result {
            questions = questions == null ? List.of() : List.copyOf(questions);
            difficultyReasons = difficultyReasons == null ? List.of() : List.copyOf(difficultyReasons);
            reviewChecklist = reviewChecklist == null ? List.of() : List.copyOf(reviewChecklist);
        }
    }

    /** The inspection service accepts only the exact draft returned by its own AI call. */
    public record ApplyRequest(Result draft) {}
}
