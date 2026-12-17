package it.andrea.karaokelyricseditor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LyricsTextNormalizerTest {

    @Test
    void replacesCurlyApostrophesAndRemovesAccentsExceptCapitalEGrave() {
        String normalized = LyricsTextNormalizer.normalize(
                "L’amore, È già bello; caffè! o\u0323\u0301", true, true, false, false);

        assertEquals("L'amore, È gia bello; caffe! o", normalized);
    }

    @Test
    void removesPunctuationButPreservesApostrophesAndTimestamps() {
        String normalized = LyricsTextNormalizer.normalize(
                "[00:12] L’amore è qui?! \"Sì...|^+<>\"", false, true, false, true);

        assertEquals("[00:12] L’amore e qui Si", normalized);
    }

    @Test
    void trimsEachLineWithoutRemovingLineBreaks() {
        String normalized = LyricsTextNormalizer.normalize(
                "  prima  \n   seconda \n", false, false, true, false);

        assertEquals("prima\nseconda\n", normalized);
    }
}
