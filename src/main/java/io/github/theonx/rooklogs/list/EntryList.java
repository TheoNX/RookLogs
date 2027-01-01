package io.github.theonx.rooklogs.list;

import io.github.theonx.rooklogs.database.read.CheckCount;
import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.database.read.EntryReader;
import io.github.theonx.rooklogs.database.read.SideCount;
import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.database.read.StoredPlayer;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.list.Overview.SideCheck;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class EntryList {

    static final int LINES = 10;

    private static final int FIRST_ROWS = 500;
    private static final int MAX_ROWS = 20_000;
    private static final int LAST_PUNISHMENTS = 5;

    private final EntryReader reader;

    public EntryList(EntryReader reader) {
        this.reader = reader;
    }

    /** Who only has entries that are not visible is not found, and the last entry is a visible one. */
    public Optional<StoredPlayer> player(String nameOrUuid, Set<Side> visible) throws SQLException {
        for (StoredPlayer player : find(nameOrUuid)) {
            List<StoredEntry> last = newest(player, visible, EntryFilter.NONE, 1);
            if (!last.isEmpty()) {
                return Optional.of(new StoredPlayer(
                        player.uuid(), player.name(), last.getFirst().entry().createdAt()));
            }
        }
        return Optional.empty();
    }

    private List<StoredPlayer> find(String nameOrUuid) throws SQLException {
        try {
            return reader.player(UUID.fromString(nameOrUuid)).stream().toList();
        } catch (IllegalArgumentException _) {
            return reader.players(nameOrUuid);
        }
    }

    public ListPage page(StoredPlayer player, Set<Side> visible, Filters filters, long now) throws SQLException {
        EntryFilter filter = filters.entryFilter(now);
        Map<Side, SideCount> counts = new EnumMap<>(Side.class);
        for (Side side : visible) {
            counts.put(side, reader.count(player, side, filter));
        }
        Set<Side> listed = filters.side().map(Set::of).orElse(visible);
        int end = filters.page() * LINES;
        List<EntryGroup> groups = groupsUntil(end, player, listed, filter, filters.isVerbose());
        List<EntryGroup> page = groups.subList(Math.min(end - LINES, groups.size()), Math.min(end, groups.size()));
        return new ListPage(player, counts, filters, List.copyOf(page), groups.size() > end);
    }

    private List<EntryGroup> groupsUntil(
            int end, StoredPlayer player, Set<Side> sides, EntryFilter filter, boolean isVerbose) throws SQLException {
        for (int limit = FIRST_ROWS; ; limit = Math.min(limit * 4, MAX_ROWS)) {
            List<StoredEntry> entries = newest(player, sides, filter, limit);
            List<EntryGroup> groups =
                    isVerbose ? entries.stream().map(EntryGroup::of).toList() : Grouping.group(entries);
            if (entries.size() < limit || limit == MAX_ROWS || isComplete(groups, end, entries.getLast())) {
                return groups;
            }
        }
    }

    // a line can still grow by rows that were not read, until they are a minute older than it
    private static boolean isComplete(List<EntryGroup> groups, int end, StoredEntry oldest) {
        return groups.size() > end
                && groups.get(end - 1).time() - oldest.entry().createdAt() >= Grouping.WINDOW_MILLIS;
    }

    private List<StoredEntry> newest(StoredPlayer player, Set<Side> sides, EntryFilter filter, int limit)
            throws SQLException {
        List<StoredEntry> entries = new ArrayList<>();
        for (Side side : sides) {
            entries.addAll(reader.newest(player, side, filter, limit));
        }
        entries.sort(StoredEntry.NEWEST_FIRST);
        return entries.subList(0, Math.min(limit, entries.size()));
    }

    public Overview overview(StoredPlayer player, Set<Side> sides) throws SQLException {
        List<StoredEntry> punishments = new ArrayList<>();
        List<SideCheck> checks = new ArrayList<>();
        for (Side side : sides) {
            punishments.addAll(reader.punishments(player, side, EntryFilter.NONE, LAST_PUNISHMENTS));
            for (CheckCount count : reader.checks(player, side, EntryFilter.NONE)) {
                checks.add(new SideCheck(side, count));
            }
        }
        punishments.sort(StoredEntry.NEWEST_FIRST);
        checks.sort(Comparator.comparingLong((SideCheck check) -> check.count().flags()).reversed());
        int shown = Math.min(LAST_PUNISHMENTS, punishments.size());
        return new Overview(player, List.copyOf(punishments.subList(0, shown)), List.copyOf(checks));
    }
}
