package com.cloudbrain.ai.llm.service;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Last line of defence before text leaves for an external model: masks identifiers that may sit in free text
 * (a phone number typed into the present illness, an ID number in a doctor's note). Prompt builders can also pass
 * explicitly known values such as the patient's name so that those values are removed even when they occur in free
 * text.
 */
public final class PromptRedactor {
    private PromptRedactor() {}

    // Mainland ID cards (18 digits, last may be X; old 15-digit form), mobile numbers, landlines with area code, e-mail.
    private static final Pattern ID_CARD = Pattern.compile("(?<![0-9A-Za-z])(\\d{17}[0-9Xx]|\\d{15})(?![0-9A-Za-z])");
    private static final Pattern MOBILE = Pattern.compile("(?<!\\d)(\\+?86[- ]?)?1[3-9]\\d[- ]?\\d{4}[- ]?\\d{4}(?!\\d)");
    private static final Pattern LANDLINE = Pattern.compile("(?<!\\d)0\\d{2,3}-\\d{7,8}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern LABELLED_NAME = Pattern.compile(
            "(?:患者(?:姓名)?|病人(?:姓名)?|就诊人|姓名)\\s*[：:]\\s*(?=[\\p{L}])[^\\s，,；;。\\n]{1,64}");
    private static final Pattern LABELLED_IDENTIFIER = Pattern.compile(
            "(?:患者编号|病历号|住院号|门诊号|就诊号|挂号号|检查号)\\s*[：:]\\s*[A-Za-z0-9][A-Za-z0-9_\\-/]{0,63}",
            Pattern.CASE_INSENSITIVE);
    private static final String MASK = "[患者信息已隐去]";

    public static String redact(String text) {
        if (text == null || text.isEmpty()) return text;
        String out = ID_CARD.matcher(text).replaceAll("[身份证号已隐去]");
        out = MOBILE.matcher(out).replaceAll("[电话已隐去]");
        out = LANDLINE.matcher(out).replaceAll("[电话已隐去]");
        out = EMAIL.matcher(out).replaceAll("[邮箱已隐去]");
        out = LABELLED_NAME.matcher(out).replaceAll(MASK);
        return LABELLED_IDENTIFIER.matcher(out).replaceAll(MASK);
    }

    /**
     * Redacts the normal identifier patterns and a set of values known by the caller.
     * The explicit values are matched case-insensitively and tolerate whitespace,
     * punctuation, and symbol separators between characters (for example 张-三 or
     * 138 0000 1234). Values shorter than two alphanumeric characters are ignored
     * to avoid masking ordinary clinical words or units.
     */
    public static String redact(String text, Collection<String> sensitiveValues) {
        String out = redact(text);
        if (out == null || out.isEmpty() || sensitiveValues == null || sensitiveValues.isEmpty()) {
            return out;
        }
        for (String value : sensitiveValues) {
            String canonical = canonical(value);
            if (canonical.codePointCount(0, canonical.length()) < 2) {
                continue;
            }
            String pattern = separatedValuePattern(canonical);
            out = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(out)
                    .replaceAll(MASK);
        }
        return out;
    }

    private static String separatedValuePattern(String canonical) {
        // The value is supplied by the caller as a confirmed identifier. Do not
        // require a word boundary: Chinese labels such as "患者张三" have no
        // boundary between the label and the name.
        StringBuilder pattern = new StringBuilder();
        canonical.codePoints().forEach(cp -> {
            pattern.append(Pattern.quote(new String(Character.toChars(cp))));
            pattern.append("[\\p{Z}\\p{P}\\p{S}]*");
        });
        return pattern.toString();
    }

    private static String canonical(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(normalized.length());
        normalized.codePoints()
                .filter(cp -> Character.isLetterOrDigit(cp))
                .forEach(out::appendCodePoint);
        return out.toString();
    }
}
