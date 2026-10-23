package com.cloudbrain.ai.llm.service;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TriageSuggestionBuilder {

    public List<String> build(String riskLevel) {
        return switch (riskLevel) {
            case "高风险" -> List.of(
                    "建议尽快线下就医或前往急诊进一步评估。",
                    "不要仅依赖线上分诊结果，若症状加重应立即就医。",
                    "就医时携带既往病史、过敏史和当前用药信息。"
            );
            case "中风险" -> List.of(
                    "建议及时挂号就诊，由医生进一步判断。",
                    "持续观察症状变化，如疼痛、发热或呼吸不适加重应提前就医。",
                    "就诊前记录症状开始时间、持续时间和诱发因素。"
            );
            default -> List.of(
                    "建议选择普通门诊或全科医学科进行初步咨询。",
                    "注意休息、补充水分，并记录症状变化。",
                    "若症状持续不缓解或出现明显加重，应及时就医。"
            );
        };
    }
}
