package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.discord.post.FlagCount;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Side;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The flags of the last ten minutes, so that a post of a ban never waits for the database. */
final class RecentFlags {

    private static final int MINUTES = 10;
    private static final long MINUTE = 60_000;

    private static final class Counts {
        private final int[] byMinute = new int[MINUTES];
        private long last;
        private String details = "";

        void add(Flag flag) {
            forgetUntil(flag.createdAt() / MINUTE);
            byMinute[(int) (last % MINUTES)] += flag.count();
            details = flag.details();
        }

        int total(long minute) {
            forgetUntil(minute);
            return Arrays.stream(byMinute).sum();
        }

        private void forgetUntil(long minute) {
            for (long next = Math.max(last + 1, minute - MINUTES + 1); next <= minute; next++) {
                byMinute[(int) (next % MINUTES)] = 0;
            }
            last = Math.max(last, minute);
        }
    }

    private record Key(Side side, UUID player) {}

    private final Map<Key, Map<String, Counts>> byPlayer = new HashMap<>();

    synchronized void add(Flag flag) {
        byPlayer.computeIfAbsent(new Key(flag.side(), flag.player()), _ -> new HashMap<>())
                .computeIfAbsent(flag.check().name(), _ -> new Counts())
                .add(flag);
    }

    synchronized List<FlagCount> of(Side side, UUID player, long now) {
        return byPlayer.getOrDefault(new Key(side, player), Map.of()).entrySet().stream()
                .map(check -> new FlagCount(
                        check.getKey(), check.getValue().total(now / MINUTE), check.getValue().details))
                .filter(flag -> flag.count() > 0)
                .toList();
    }

    synchronized void forgetOld(long now) {
        byPlayer.values().removeIf(checks -> {
            checks.values().removeIf(counts -> counts.total(now / MINUTE) == 0);
            return checks.isEmpty();
        });
    }
}
