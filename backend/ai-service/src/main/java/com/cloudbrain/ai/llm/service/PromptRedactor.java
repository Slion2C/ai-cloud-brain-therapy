package com.cloudbrain.ai.llm.service;

import com.cloudbrain.common.security.SensitiveDataRedactor;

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

    private static final String MASK = SensitiveDataRedactor.MASK_PATIENT;

    public static String redact(String text) {
        return SensitiveDataRedactor.redact(text);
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
