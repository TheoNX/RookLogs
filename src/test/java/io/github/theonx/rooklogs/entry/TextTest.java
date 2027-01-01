package io.github.theonx.rooklogs.entry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TextTest {

    @Test
    void takesOutWhatADatabaseRefuses() {
        assertEquals("ab", Text.clean("a\0b", 10));
        assertEquals("ab", Text.clean("a\uD83Db", 10));
        assertEquals("a😀b", Text.clean("a😀b", 10));
    }

    @Test
    void takesOutOldColourCodes() {
        assertEquals("vanilla", Text.clean("\u00a7k\u00a74vanilla", 10));
        assertEquals("vanilla", Text.clean("\u00a7\u00a7kkvanilla", 20));
        assertEquals("vanilla", Text.clean("\u00a7\0kvanilla", 20));
        assertEquals("5 \u00a7 x", Text.clean("5 \u00a7 x", 10));
    }

    @Test
    void aKickScreenBecomesOneLine() {
        assertEquals("Kicked Reason: Spam", Text.clean("Kicked\r\n\nReason: Spam", 30));
    }

    @Test
    void cutsWithoutSplittingACharacter() {
        assertEquals("abc", Text.clean("abcd", 3));
        assertEquals("ab", Text.clean("ab😀", 3));
    }
}
