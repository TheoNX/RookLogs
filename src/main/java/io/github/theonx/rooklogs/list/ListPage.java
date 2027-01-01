package io.github.theonx.rooklogs.list;

import io.github.theonx.rooklogs.database.read.SideCount;
import io.github.theonx.rooklogs.database.read.StoredPlayer;
import io.github.theonx.rooklogs.entry.Side;
import java.util.List;
import java.util.Map;

public record ListPage(
        StoredPlayer player, Map<Side, SideCount> counts, Filters filters, List<EntryGroup> groups, boolean hasNext) {

    long hidden() {
        return filters.showsHidden()
                ? 0
                : counts.entrySet().stream()
                        .filter(count -> filters.side().map(count.getKey()::equals).orElse(true))
                        .mapToLong(count -> count.getValue().hiddenFlags())
                        .sum();
    }

    long shown(Side side) {
        SideCount count = counts.get(side);
        return count.punishments() + count.alertedFlags() + (filters.showsHidden() ? count.hiddenFlags() : 0);
    }
}
