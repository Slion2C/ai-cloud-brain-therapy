package com.cloudbrain.common.security;

import java.util.regex.Pattern;

/**
 * Shared last-line redaction for logs, error responses and AI prompts.
 * Masks direct identifiers while preserving ordinary clinical numbers and dates.
 */
public final class SensitiveDataRedactor {
    private SensitiveDataRedactor() {}

    public static final String MASK_PATIENT = "[患者信息已隐去]";
    public static final String MASK_PHONE = "[电话已隐去]";
    public static final String MASK_ID_CARD = "[身份证号已隐去]";
    public static final String MASK_EMAIL = "[邮箱已隐去]";
    public static final String MASK_TOKEN = "[令牌已隐去]";
    public static final String MASK_SECRET = "[已隐去]";
    public static final String MASK_ADDRESS = "[地址已隐去]";

    private static final Pattern ID_CARD = Pattern.compile(
            "(?<![0-9A-Za-z])(\\d{17}[0-9Xx]|\\d{15})(?![0-9A-Za-z])");
    private static final Pattern MOBILE = Pattern.compile(
            "(?<!\\d)(\\+?86[- ]?)?1[3-9]\\d[- ]?\\d{4}[- ]?\\d{4}(?!\\d)");
    private static final Pattern LANDLINE = Pattern.compile(
            "(?<!\\d)0\\d{2,3}[- ]?\\d{7,8}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern JWT = Pattern.compile(
            "\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b");
    private static final Pattern BEARER = Pattern.compile(
            "(?i)\\b(?:Bearer|Token)\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern SENSITIVE_ASSIGNMENT = Pattern.compile(
            "(?i)(\"?(?:password|passwd|pwd|secret|token|access[-_]?token|refresh[-_]?token|api[-_]?key|authorization)\"?\\s*[:=]\\s*\"?)(?!\\[)[^\\s,;，；\"'}\\]\\)]+");
    private static final Pattern LABELLED_NAME = Pattern.compile(
            "(?:患者(?:姓名)?|病人(?:姓名)?|就诊人|姓名)\\s*[：:]\\s*(?=[\\p{L}])[^\\s，,；;。\\n]{1,64}");
    private static final Pattern LABELLED_IDENTIFIER = Pattern.compile(
            "(?:患者编号|病历号|住院号|门诊号|就诊号|挂号号|检查号)\\s*[：:]\\s*[A-Za-z0-9][A-Za-z0-9_\\-/]{0,63}",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LABELLED_PERSONAL_VALUE = Pattern.compile(
            "(?:身份证(?:号码|号)?|证件(?:号码|号)?|护照号|银行卡号|手机号|手机号码|联系电话|联系方式)\\s*[：:]\\s*[^\\s，,；;。\\n]{1,120}");
    private static final Pattern LABELLED_ADDRESS = Pattern.compile(
            "(?:家庭住址|现住址|联系地址|住址|地址)\\s*[：:]\\s*[^\\n，,；;]{1,120}");

    /**
     * Redacts direct identifiers and credential-like assignments from free text.
     * Null/empty input is returned unchanged.
     */
    public static String redact(String text) {
        if (text == null || text.isEmpty()) return text;
        String out = ID_CARD.matcher(text).replaceAll(MASK_ID_CARD);
        out = MOBILE.matcher(out).replaceAll(MASK_PHONE);
        out = LANDLINE.matcher(out).replaceAll(MASK_PHONE);
        out = EMAIL.matcher(out).replaceAll(MASK_EMAIL);
        out = JWT.matcher(out).replaceAll(MASK_TOKEN);
        out = BEARER.matcher(out).replaceAll(MASK_TOKEN);
        out = SENSITIVE_ASSIGNMENT.matcher(out).replaceAll("$1" + MASK_SECRET);
        out = LABELLED_NAME.matcher(out).replaceAll(MASK_PATIENT);
        out = LABELLED_IDENTIFIER.matcher(out).replaceAll(MASK_PATIENT);
        out = LABELLED_PERSONAL_VALUE.matcher(out).replaceAll(MASK_PATIENT);
        return LABELLED_ADDRESS.matcher(out).replaceAll(MASK_ADDRESS);
    }

    /** Masks a phone number for user-facing responses while keeping a readable prefix/suffix. */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return phone;
        String value = phone.trim();
        if (value.length() <= 4) return "****";
        if (value.length() < 7) return value.charAt(0) + "****" + value.charAt(value.length() - 1);
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }
}
