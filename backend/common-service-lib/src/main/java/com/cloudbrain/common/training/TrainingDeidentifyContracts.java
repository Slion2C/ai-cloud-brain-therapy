package com.cloudbrain.common.training;

import java.util.List;
import com.cloudbrain.common.BusinessException;

/** Internal contract for turning a server-scrubbed visit snapshot into teaching prose. */
public final class TrainingDeidentifyContracts {
    private TrainingDeidentifyContracts() {}

    public record Request(String title, String triageSummary, String consultation,
                          List<String> examItems, List<String> labItems,
                          String reports, String snapshot) {
        public Request {
            examItems = examItems == null ? List.of() : List.copyOf(examItems);
            labItems = labItems == null ? List.of() : List.copyOf(labItems);
        }
    }

    public record Result(String sanitizedTitle, String triageSummary, String consultation,
                         String sceneNotes, String reports, List<String> reviewPrompts,
                         boolean modelUsed) {
        public Result {
            reviewPrompts = reviewPrompts == null ? List.of() : List.copyOf(reviewPrompts);
        }
    }

    /** Both services enforce the same bounds. No partially populated result can
     * be turned into a reviewable draft by an old/misconfigured AI service. */
    public static void requireComplete(Result r) {
        if(r==null || !r.modelUsed()) throw new BusinessException("AI 脱敏结果不完整");
        requireText(r.sanitizedTitle(),128);
        requireText(r.triageSummary(),1200);
        requireText(r.consultation(),4000);
        requireText(r.sceneNotes(),500);
        requireText(r.reports(),6000);
        if(r.reviewPrompts().isEmpty() || r.reviewPrompts().size()>12) throw new BusinessException("AI 脱敏复核提示不完整");
        r.reviewPrompts().forEach(p -> requireText(p,200));
    }
    private static void requireText(String s,int max) {
        if(s==null || s.isBlank() || s.length()>max) throw new BusinessException("AI 脱敏结果结构或长度无效");
    }
}
