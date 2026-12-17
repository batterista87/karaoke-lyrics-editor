package it.andrea.karaokelyricseditor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LyricsTextNormalizer {

    private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("\\[\\d{2}:\\d{2}\\]");

    private LyricsTextNormalizer() {
    }

    static String normalize(String text, List<TextReplacement> replacements, boolean trimLines) {
        Matcher timestampMatcher = TIMESTAMP_PATTERN.matcher(text);
        StringBuilder result = new StringBuilder(text.length());
        int previousEnd = 0;
        while (timestampMatcher.find()) {
            appendReplacements(result, text.substring(previousEnd, timestampMatcher.start()), replacements);
            result.append(timestampMatcher.group());
            previousEnd = timestampMatcher.end();
        }
        appendReplacements(result, text.substring(previousEnd), replacements);
        String normalized = result.toString();
        return trimLines ? normalized.replaceAll("(?m)^[\\h]+|[\\h]+$", "") : normalized;
    }

    private static void appendReplacements(
            StringBuilder result, String text, List<TextReplacement> replacements) {
        String replaced = text;
        for (TextReplacement replacement : replacements) {
            if (!replacement.find().isEmpty()) {
                replaced = replacement.characterSet()
                        ? replaceCharacterSet(replaced, replacement)
                        : replaced.replace(replacement.find(), replacement.replacement());
            }
        }
        result.append(replaced);
    }

    private static String replaceCharacterSet(String text, TextReplacement replacement) {
        Set<Integer> characters = new HashSet<>();
        replacement.find().codePoints().forEach(characters::add);

        StringBuilder result = new StringBuilder(text.length());
        text.codePoints().forEach(codePoint -> {
            if (characters.contains(codePoint)) {
                result.append(replacement.replacement());
            } else {
                result.appendCodePoint(codePoint);
            }
        });
        return result.toString();
    }
}
