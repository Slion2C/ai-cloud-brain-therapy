package com.cloudbrain.common.training;

import java.util.List;

/** Training case difficulty rating: inspection-service builds de-identified structural features, ai-service suggests 1–5 stars. */
public final class DifficultyContracts {
    private DifficultyContracts() {}
    /** features is a server-built JSON summary of the case (stage structure and teacher keys); it never carries patient identifiers. */
    public record Request(String caseType,String title,String features) {}
    public record Result(int stars,List<String> reasons) {}
}
