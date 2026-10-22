package com.cloudbrain.common.training;

import java.util.List;

/** Training case difficulty rating: inspection-service builds de-identified structural features, ai-service suggests 1–5 stars. */
public final class DifficultyContracts {
    private DifficultyContracts() {}
    /** features is a server-built JSON summary of the case (stage structure and teacher keys); it never carries patient identifiers. */
    public record Request(String caseType,String title,String features) {}
    /** topic, group and note are optional. Older model responses omit them. */
    public record Result(int stars,List<String> reasons,String topic,String group,String note) {
        public Result(int stars,List<String> reasons) { this(stars,reasons,null,null,null); }
        public Result {
            reasons = reasons == null ? List.of() : List.copyOf(reasons);
            topic = blank(topic);
            group = blank(group);
            note = blank(note);
        }
        private static String blank(String value) {
            if (value == null) return null;
            String trimmed = value.strip();
            return trimmed.isEmpty() ? null : trimmed;
        }
    }
}
