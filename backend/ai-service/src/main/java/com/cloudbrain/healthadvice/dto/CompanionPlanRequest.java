package com.cloudbrain.healthadvice.dto;

import java.util.List;

/** 患者端健康副驾的轻量输入。患者可以只选择关注方向，也可以补充一句当下感受。 */
public record CompanionPlanRequest(
        String feeling,
        String focus,
        List<String> completedActionIds
) {
}

