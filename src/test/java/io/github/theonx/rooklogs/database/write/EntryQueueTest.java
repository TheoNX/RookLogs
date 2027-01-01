package io.github.theonx.rooklogs.database.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.List;
import org.junit.jupiter.api.Test;

class EntryQueueTest {

    private static final int SECOND = 1_000;

    private final EntryQueue queue = new EntryQueue(3, 1);

    private void flag(int player, long time) {
        queue.add(Entries.flag(Side.ROOK, player, time), SECOND);
    }

    @Test
    void flagsWithinASecondAreOneEntry() {
        flag(1, 0);
        flag(1, 999);
        assertTrue(queue.take(10, 999).isEmpty());
        flag(1, 1_000);
        List<Entry> taken = queue.take(10, 2_000);
        assertEquals(List.of(2, 1), taken.stream().map(entry -> ((Flag) entry).count()).toList());
    }

    @Test
    void aPunishmentClosesTheEntriesOfItsPlayerOnly() {
        flag(1, 0);
        flag(2, 0);
        queue.add(Entries.ban(Side.ROOK, 1, 10));
        flag(1, 20);
        List<Entry> taken = queue.take(10, 30);
        assertEquals(List.of(10L, 0L), taken.stream().map(Entry::createdAt).toList());
        assertEquals(2, queue.size());
    }

    @Test
    void flagsNeverPushOutAPunishment() {
        for (int player = 0; player < 5; player++) {
            flag(player, 0);
        }
        assertEquals(2, queue.dropped());
        queue.add(Entries.ban(Side.ROOK, 1, 10));
        queue.add(Entries.ban(Side.ROOK, 1, 11));
        assertEquals(3, queue.dropped());
        assertTrue(queue.take(1, SECOND).getFirst() instanceof Punishment);
    }

    @Test
    void aClosedQueueGivesOutWhatIsOpen() {
        flag(1, 0);
        queue.close();
        flag(2, 0);
        assertEquals(1, queue.take(10, 0).size());
        assertEquals(1, queue.dropped());
    }

    @Test
    void aClockThatWasSetBackKeepsNothingOpen() {
        flag(1, 1_000_000);
        assertEquals(1, queue.take(10, 0).size());
    }
}
