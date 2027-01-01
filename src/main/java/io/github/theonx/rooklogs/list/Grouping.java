package io.github.theonx.rooklogs.list;

import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Side;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Combines what one check flagged within a minute, but never across a punishment. */
final class Grouping {

    static final long WINDOW_MILLIS = Duration.ofMinutes(1).toMillis();

    private record Same(Side side, Check check, Flag.Kind kind, String server) {}

    private final List<EntryGroup> groups = new ArrayList<>();
    private final Map<Same, Integer> open = new HashMap<>();

    private Grouping() {}

    static List<EntryGroup> group(List<StoredEntry> newestFirst) {
        Grouping grouping = new Grouping();
        newestFirst.forEach(grouping::add);
        return grouping.groups;
    }

    private void add(StoredEntry stored) {
        if (!(stored.entry() instanceof Flag flag)) {
            open.clear();
            groups.add(EntryGroup.of(stored));
            return;
        }
        Same same = new Same(flag.side(), flag.check(), flag.kind(), stored.server());
        Integer index = open.get(same);
        if (index != null && groups.get(index).time() - flag.createdAt() < WINDOW_MILLIS) {
            groups.set(index, groups.get(index).and(flag));
            return;
        }
        open.put(same, groups.size());
        groups.add(EntryGroup.of(stored));
    }
}
