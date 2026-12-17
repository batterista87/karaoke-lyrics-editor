package it.andrea.karaokelyricseditor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LyricsTextNormalizerTest {

    @Test
    void appliesConfiguredReplacementsAndAllowsAnEmptyReplacement() {
        String normalized = LyricsTextNormalizer.normalize(
                "L’amore, È già bello; caffè!",
                List.of(new TextReplacement("’", "'"),
                        new TextReplacement("è", "e"),
                        new TextReplacement("!", "")),
                false);

        assertEquals("L'amore, È già bello; caffe", normalized);
    }

    @Test
    void preservesTimestampsEvenWhenReplacementMatchesTheirCharacters() {
        String normalized = LyricsTextNormalizer.normalize(
                "[00:12] !canzone!",
                List.of(new TextReplacement(":", ""),
                        new TextReplacement("0", "x"),
                        new TextReplacement("!", "")),
                false);

        assertEquals("[00:12] canzone", normalized);
    }

    @Test
    void removesEachCharacterInACharacterGroupAndPreservesTimestamps() {
        String normalized = LyricsTextNormalizer.normalize(
                "[00:12] a,b.c-d! 0",
                List.of(new TextReplacement("0:,.!-", "", true)),
                false);

        assertEquals("[00:12] abcd ", normalized);
    }

    @Test
    void trimsEachLineWithoutRemovingLineBreaks() {
        String normalized = LyricsTextNormalizer.normalize(
                "  prima  \n   seconda \n", List.of(), true);

        assertEquals("prima\nseconda\n", normalized);
    }

    @Test
    void savesAndLoadsReplacementRulesIncludingEmptyReplacement(@TempDir Path tempDir) {
        AppConfig config = new AppConfig(tempDir.resolve("config.properties"));
        List<TextReplacement> rules = List.of(
                new TextReplacement("’", "'"),
                new TextReplacement("!,.-", "", true));

        config.setTextReplacements(rules);

        assertEquals(rules, new AppConfig(tempDir.resolve("config.properties")).getTextReplacements());
    }
}
