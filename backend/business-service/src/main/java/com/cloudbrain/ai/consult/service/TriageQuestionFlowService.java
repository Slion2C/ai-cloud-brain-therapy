package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.CollectedTriageInfo;
import com.cloudbrain.triage.domain.TriageMessage;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TriageQuestionFlowService {

    public static final String SYMPTOM_DESCRIPTION = "symptomDescription";
    public static final String DURATION = "duration";
    public static final String AGE = "age";
    public static final String GENDER = "gender";
    public static final String PAST_HISTORY = "pastHistory";
    public static final String ALLERGY_HISTORY = "allergyHistory";
    public static final String CURRENT_MEDICATION = "currentMedication";
    public static final String FEVER = "fever";
    public static final String PAIN_LEVEL = "painLevel";

    private static final List<String> ORDERED_KEYS = List.of(
            SYMPTOM_DESCRIPTION,
            DURATION,
            AGE,
            GENDER,
            PAST_HISTORY,
            ALLERGY_HISTORY,
            CURRENT_MEDICATION,
            FEVER,
            PAIN_LEVEL
    );

    public NextQuestionResult collect(List<TriageMessage> messages) {
        Map<String, String> answers = new LinkedHashMap<>();
        for (TriageMessage message : messages) {
            if ("PATIENT".equals(message.getRole()) && message.getQuestionKey() != null) {
                answers.put(message.getQuestionKey(), message.getContent());
            }
        }
        CollectedTriageInfo collectedInfo = toCollectedInfo(answers);
        for (String key : ORDERED_KEYS) {
            if (!answers.containsKey(key)) {
                return new NextQuestionResult(key, questionFor(key), false, null, collectedInfo);
            }
            String raw = answers.get(key);
            ValidationResult validation = validate(key, raw);
            if (!validation.isValid()) {
                return new NextQuestionResult(key, questionFor(key, validation.errorMessage()), false, null, collectedInfo);
            }
        }
        return new NextQuestionResult(null, null, true, collectedInfo, collectedInfo);
    }

    public String nextQuestionKey(List<TriageMessage> messages) {
        return collect(messages).questionKey();
    }

    public String firstMissingQuestionKey(List<TriageMessage> messages) {
        NextQuestionResult result = collect(messages);
        return result.completed() ? null : result.questionKey();
    }

    public String questionFor(String questionKey) {
        return questionFor(questionKey, null);
    }

    private String questionFor(String questionKey, String errorMessage) {
        String prefix = errorMessage == null || errorMessage.isBlank() ? "" : errorMessage + " ";
        return switch (questionKey) {
            case SYMPTOM_DESCRIPTION -> prefix + "请描述您当前最主要的不适症状。";
            case DURATION -> prefix + "这种症状已经持续多长时间了？";
            case AGE -> prefix + "请填写您的年龄，输入 0 到 120 之间的数字。";
            case GENDER -> prefix + "请填写您的性别，可输入男、女或未知。";
            case PAST_HISTORY -> prefix + "请说明既往史，如果没有可输入“无”。";
            case ALLERGY_HISTORY -> prefix + "请说明过敏史，如果没有可输入“无”。";
            case CURRENT_MEDICATION -> prefix + "请说明当前用药情况，如果没有可输入“无”。";
            case FEVER -> prefix + "是否发热？可输入“是/否/有/无/发烧/没有”。";
            case PAIN_LEVEL -> prefix + "请给当前疼痛程度打分，0 表示无痛，10 表示最严重疼痛。";
            default -> prefix + "请继续补充问诊信息。";
        };
    }

    private CollectedTriageInfo toCollectedInfo(Map<String, String> answers) {
        return new CollectedTriageInfo(
                text(answers.get(SYMPTOM_DESCRIPTION)),
                text(answers.get(DURATION)),
                parseInteger(answers.get(AGE)),
                text(answers.get(GENDER)),
                text(answers.get(PAST_HISTORY)),
                text(answers.get(ALLERGY_HISTORY)),
                text(answers.get(CURRENT_MEDICATION)),
                parseFever(answers.get(FEVER)),
                parseInteger(answers.get(PAIN_LEVEL))
        );
    }

    private ValidationResult validate(String questionKey, String raw) {
        if (raw == null || raw.isBlank()) {
            return ValidationResult.invalid("该项不能为空。");
        }
        if (AGE.equals(questionKey)) {
            Integer age = parseInteger(raw);
            if (age == null || age < 0 || age > 120) {
                return ValidationResult.invalid("年龄格式不正确。");
            }
        }
        if (GENDER.equals(questionKey) && !List.of("男", "女", "未知").contains(raw.trim())) {
            return ValidationResult.invalid("性别格式不正确。");
        }
        if (FEVER.equals(questionKey) && parseFever(raw) == null) {
            return ValidationResult.invalid("发热信息无法识别。");
        }
        if (PAIN_LEVEL.equals(questionKey)) {
            Integer painLevel = parseInteger(raw);
            if (painLevel == null || painLevel < 0 || painLevel > 10) {
                return ValidationResult.invalid("疼痛等级格式不正确。");
            }
        }
        return ValidationResult.valid();
    }

    private String text(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private Integer parseInteger(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private Boolean parseFever(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toLowerCase();
        if (List.of("是", "有", "发热", "发烧", "true", "yes", "y").contains(value)) {
            return true;
        }
        if (List.of("否", "无", "没有", "false", "no", "n").contains(value)) {
            return false;
        }
        return null;
    }

    public record NextQuestionResult(
            String questionKey,
            String reply,
            boolean completed,
            CollectedTriageInfo completedInfo,
            CollectedTriageInfo collectedInfo
    ) {
    }

    private static class ValidationResult {
        private final boolean valid;
        private final String errorMessage;

        private ValidationResult(boolean valid, String errorMessage) {
            this.valid = valid;
            this.errorMessage = errorMessage;
        }

        static ValidationResult valid() {
            return new ValidationResult(true, null);
        }

        static ValidationResult invalid(String errorMessage) {
            return new ValidationResult(false, errorMessage);
        }

        boolean isValid() {
            return valid;
        }

        String errorMessage() {
            return errorMessage;
        }
    }
}
