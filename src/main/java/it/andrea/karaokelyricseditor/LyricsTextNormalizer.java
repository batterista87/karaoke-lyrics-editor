package it.andrea.karaokelyricseditor;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LyricsTextNormalizer {

    private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("\\[\\d{2}:\\d{2}\\]");

    private LyricsTextNormalizer() {
    }

    static String normalize(
            String text,
            boolean replaceApostrophes,
            boolean removeAccents,
            boolean trimLines,
            boolean removePunctuation) {
        String normalized = text;
        if (replaceApostrophes) {
            normalized = normalized.replace('\u2018', '\'')
                    .replace('\u2019', '\'')
                    .replace('\u02bc', '\'');
        }
        if (removeAccents) {
            normalized = removeAccents(normalized);
        }
        if (removePunctuation) {
            normalized = removePunctuation(normalized);
        }
        if (trimLines) {
            normalized = normalized.replaceAll("(?m)^[\\h]+|[\\h]+$", "");
        }
        return normalized;
    }

    private static String removeAccents(String text) {
        String composed = Normalizer.normalize(text, Normalizer.Form.NFC);
        StringBuilder result = new StringBuilder(composed.length());
        composed.codePoints().forEach(codePoint -> {
            if (codePoint == '\u00c8') {
                result.appendCodePoint(codePoint);
            } else if (Character.isLetter(codePoint)) {
                String decomposed = Normalizer.normalize(
                        new String(Character.toChars(codePoint)), Normalizer.Form.NFD);
                decomposed.codePoints()
                        .filter(value -> !isCombiningMark(value))
                        .forEach(result::appendCodePoint);
            } else if (isCombiningMark(codePoint)) {
                // Discard any remaining combining accents after normalization.
            } else {
                result.appendCodePoint(codePoint);
            }
        });
        return result.toString();
    }

    private static boolean isCombiningMark(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static String removePunctuation(String text) {
        Matcher timestampMatcher = TIMESTAMP_PATTERN.matcher(text);
        StringBuilder result = new StringBuilder(text.length());
        int previousEnd = 0;
        while (timestampMatcher.find()) {
            appendWithoutPunctuation(result, text, previousEnd, timestampMatcher.start());
            result.append(timestampMatcher.group());
            previousEnd = timestampMatcher.end();
        }
        appendWithoutPunctuation(result, text, previousEnd, text.length());
        return result.toString();
    }

    private static void appendWithoutPunctuation(StringBuilder result, String text, int start, int end) {
        for (int index = start; index < end;) {
            int codePoint = text.codePointAt(index);
            if (!isPunctuation(codePoint) || isApostrophe(codePoint)) {
                result.appendCodePoint(codePoint);
            }
            index += Character.charCount(codePoint);
        }
    }

    private static boolean isApostrophe(int codePoint) {
        return codePoint == '\''
                || codePoint == '\u2018'
                || codePoint == '\u2019'
                || codePoint == '\u02bc';
    }

    private static boolean isPunctuation(int codePoint) {
        if (codePoint == '|' || codePoint == '^' || codePoint == '+'
                || codePoint == '<' || codePoint == '>') {
            return true;
        }
        return switch (Character.getType(codePoint)) {
            case Character.CONNECTOR_PUNCTUATION,
                    Character.DASH_PUNCTUATION,
                    Character.START_PUNCTUATION,
                    Character.END_PUNCTUATION,
                    Character.INITIAL_QUOTE_PUNCTUATION,
                    Character.FINAL_QUOTE_PUNCTUATION,
                    Character.OTHER_PUNCTUATION -> true;
            default -> false;
        };
    }
}
