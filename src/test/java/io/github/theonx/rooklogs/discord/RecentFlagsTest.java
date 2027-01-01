package io.github.theonx.rooklogs.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.theonx.rooklogs.discord.post.FlagCount;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Side;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecentFlagsTest {

    private static final long MINUTE = 60_000;

    @Test
    void onlyTheLastTenMinutesCount() {
        RecentFlags flags = new RecentFlags();
        for (long minute : new long[] {100, 100, 105, 109}) {
            flags.add(Entries.flag(Side.ROOK, 1, minute * MINUTE));
        }
        assertEquals(List.of(new FlagCount("Attack (Reach)", 4, "3.4 blocks")), flags.of(Side.ROOK, Entries.player(1), 109 * MINUTE));
        assertEquals(2, flags.of(Side.ROOK, Entries.player(1), 110 * MINUTE).getFirst().count());
        assertEquals(List.of(), flags.of(Side.ROOK, Entries.player(1), 300 * MINUTE));
        assertEquals(List.of(), flags.of(Side.ROOK, Entries.player(2), 109 * MINUTE));
    }
}
