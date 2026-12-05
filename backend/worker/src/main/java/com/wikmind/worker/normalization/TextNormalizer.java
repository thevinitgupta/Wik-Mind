package com.wikmind.worker.normalization;

import java.text.Normalizer;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure text normalization steps. {@link #basic} is safe for code; {@link #prose} also rewrites whitespace.
 */
public final class TextNormalizer {

    private static final Pattern LINE_BREAKS = Pattern.compile("\\r\\n?");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]|[\\u00AD\\uFEFF\\u200B]");
    private static final Pattern HYPHENATED_BREAK = Pattern.compile("(\\p{L})-\\n(\\p{Ll})");
    private static final Pattern HORIZONTAL_SPACE = Pattern.compile("[ \\t\\u00A0\\u2000-\\u200A\\u202F\\u3000]+");
    private static final Pattern SPACE_AROUND_NEWLINE = Pattern.compile(" ?\\n ?");
    private static final Pattern NEWLINES = Pattern.compile("\\n+");
    private static final Pattern EXCESS_NEWLINES = Pattern.compile("\\n{3,}");
    private static final Map<Character, String> LIGATURES = Map.of(
            '\uFB00', "ff", '\uFB01', "fi", '\uFB02', "fl", '\uFB03', "ffi",
            '\uFB04', "ffl", '\uFB05', "st", '\uFB06', "st");

    private TextNormalizer() {
    }

    public static String basic(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFC);
        normalized = LINE_BREAKS.matcher(normalized).replaceAll("\n");
        return CONTROL.matcher(normalized).replaceAll("");
    }

    public static String prose(String text, boolean dehyphenate) {
        String normalized = replaceLigatures(basic(text));
        if (dehyphenate) {
            normalized = HYPHENATED_BREAK.matcher(normalized).replaceAll("$1$2");
        }
        normalized = HORIZONTAL_SPACE.matcher(normalized).replaceAll(" ");
        normalized = SPACE_AROUND_NEWLINE.matcher(normalized).replaceAll("\n");
        normalized = EXCESS_NEWLINES.matcher(normalized).replaceAll("\n\n");
        return normalized.strip();
    }

    public static String code(String text) {
        return basic(text).stripTrailing();
    }

    /**
     * Prose normalization that also joins soft line breaks, for single-paragraph blocks.
     */
    public static String inline(String text, boolean dehyphenate) {
        return NEWLINES.matcher(prose(text, dehyphenate)).replaceAll(" ");
    }

    static String replaceLigatures(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String replacement = LIGATURES.get(c);
            if (replacement != null) {
                out.append(replacement);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}