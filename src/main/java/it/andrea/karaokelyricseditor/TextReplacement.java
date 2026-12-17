package it.andrea.karaokelyricseditor;

record TextReplacement(String find, String replacement, boolean characterSet) {

    TextReplacement(String find, String replacement) {
        this(find, replacement, false);
    }
}
