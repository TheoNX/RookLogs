package io.github.theonx.rooklogs.list;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Side;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class GroupingTest {

    private static List<Integer> counts(Entry... entries) {
        List<StoredEntry> stored = Arrays.stream(entries)
                .map(entry -> new StoredEntry(entry, "Lobby"))
                .sorted(StoredEntry.NEWEST_FIRST)
                .toList();
        return Grouping.group(stored).stream().map(EntryGroup::count).toList();
    }

    @Test
    void flagsOfAMinuteAreOneLine() {
        assertEquals(
                List.of(2, 1),
                counts(
                        Entries.flag(Side.ROOK, 1, 0),
                        Entries.flag(Side.ROOK, 1, 60_000),
                        Entries.flag(Side.ROOK, 1, 119_999)));
    }

    @Test
    void checksAndAnticheatsStayApart() {
        assertEquals(
                List.of(2, 1, 3),
                counts(
                        Entries.flag(Side.ROOK, 1, 30),
                        Entries.flag(Side.POLAR, 1, 20),
                        Entries.hidden(Side.ROOK, 1, 10, new Check("fly", "check", "Fly")),
                        Entries.flag(Side.ROOK, 1, 5)));
    }

    @Test
    void noLineCrossesAPunishment() {
        assertEquals(
                List.of(1, 1, 2),
                counts(
                        Entries.flag(Side.ROOK, 1, 10),
                        Entries.flag(Side.ROOK, 1, 20),
                        Entries.ban(Side.ROOK, 1, 20),
                        Entries.flag(Side.ROOK, 1, 30)));
    }
}
