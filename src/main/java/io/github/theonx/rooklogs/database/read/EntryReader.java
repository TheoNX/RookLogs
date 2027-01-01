package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public final class EntryReader implements AutoCloseable {

    @FunctionalInterface
    private interface Mapper<T> {
        T map(ResultSet result) throws SQLException;
    }

    private static final String CHECK_COLUMNS = "c.check_key, c.type AS check_type, c.name AS check_name";

    private static final int SAME_NAME = 20;

    private final Connection connection;
    private final Dialect dialect;
    private final TimeLimit timeLimit;

    public EntryReader(Connection connection, Dialect dialect, TimeLimit timeLimit) {
        this.connection = connection;
        this.dialect = dialect;
        this.timeLimit = timeLimit;
    }

    public Optional<StoredPlayer> player(UUID uuid) throws SQLException {
        return players(new Conditions().add("uuid = ?", uuid)).stream().findFirst();
    }

    /** Several can have had the same name. The one seen last is the first. */
    public List<StoredPlayer> players(String name) throws SQLException {
        return players(new Conditions().add("name_lower = ?", name.toLowerCase(Locale.ROOT)));
    }

    private List<StoredPlayer> players(Conditions conditions) throws SQLException {
        String sql = "SELECT uuid, name, last_seen FROM rooklogs_player" + conditions.sql()
                + " ORDER BY last_seen DESC LIMIT " + SAME_NAME;
        return query(sql, conditions, result -> new StoredPlayer(
                        dialect.uuid(result, "uuid"), result.getString("name"), result.getLong("last_seen")));
    }

    public List<StoredEntry> newest(StoredPlayer player, Side side, EntryFilter filter, int limit)
            throws SQLException {
        List<StoredEntry> entries = new ArrayList<>(flags(player, side, filter, limit));
        entries.addAll(punishments(player, side, filter, limit));
        entries.sort(StoredEntry.NEWEST_FIRST);
        return List.copyOf(entries.subList(0, Math.min(limit, entries.size())));
    }

    private List<StoredEntry> flags(StoredPlayer player, Side side, EntryFilter filter, int limit)
            throws SQLException {
        Conditions conditions = flagConditions(player, side, filter);
        return query(
                selectNewest(side, Table.FLAG, conditions, limit),
                conditions,
                result -> new Row(result, dialect).flag(side, player));
    }

    public List<StoredEntry> punishments(StoredPlayer player, Side side, EntryFilter filter, int limit)
            throws SQLException {
        Conditions conditions = conditions(player, side, Table.PUNISHMENT, filter);
        return query(
                selectNewest(side, Table.PUNISHMENT, conditions, limit),
                conditions,
                result -> new Row(result, dialect).punishment(side, player));
    }

    public List<CheckCount> checks(StoredPlayer player, Side side, EntryFilter filter) throws SQLException {
        Conditions conditions = flagConditions(player, side, filter);
        String sql = "SELECT " + CHECK_COLUMNS + ", SUM(e.count) AS flags, MAX(e.created_at) AS last_flag"
                + from(side, Table.FLAG) + joinCheck(side) + conditions.sql()
                + " GROUP BY c.check_key, c.type, c.name ORDER BY flags DESC, check_name";
        return query(sql, conditions, result -> new CheckCount(
                new Row(result, dialect).check(), result.getLong("flags"), result.getLong("last_flag")));
    }

    public SideCount count(StoredPlayer player, Side side, EntryFilter filter) throws SQLException {
        Conditions flagged = conditions(player, side, Table.FLAG, filter);
        String flags = "SELECT SUM(CASE WHEN e.alerted THEN e.count ELSE 0 END) AS alerted,"
                + " SUM(CASE WHEN e.alerted THEN 0 ELSE e.count END) AS hidden"
                + from(side, Table.FLAG) + flagged.sql();
        Conditions punished = conditions(player, side, Table.PUNISHMENT, filter);
        String punishments = "SELECT COUNT(*)" + from(side, Table.PUNISHMENT) + punished.sql();
        long count = query(punishments, punished, result -> result.getLong(1)).getFirst();
        return query(flags, flagged, result ->
                        new SideCount(result.getLong("alerted"), result.getLong("hidden"), count))
                .getFirst();
    }

    public boolean hasEntries(Side side) throws SQLException {
        return hasRows(Table.FLAG.of(side)) || hasRows(Table.PUNISHMENT.of(side));
    }

    private boolean hasRows(String table) throws SQLException {
        return !query("SELECT 1 FROM " + table + " LIMIT 1", new Conditions(), result -> true).isEmpty();
    }

    private Conditions flagConditions(StoredPlayer player, Side side, EntryFilter filter) throws SQLException {
        Conditions conditions = conditions(player, side, Table.FLAG, filter);
        return filter.alertedOnly() ? conditions.add("e.alerted = TRUE") : conditions;
    }

    private Conditions conditions(StoredPlayer player, Side side, Table table, EntryFilter filter)
            throws SQLException {
        Conditions conditions = new Conditions().add("e.player = ?", player.uuid());
        if (filter.from() != null) {
            conditions.add("e.created_at >= ?", filter.from());
        }
        if (filter.until() != null) {
            conditions.add("e.created_at < ?", filter.until());
        }
        if (filter.minLevel() != null) {
            conditions.add("e.level >= ?", filter.minLevel());
        }
        if (!filter.kinds().isEmpty()) {
            table.addKinds(conditions, filter.kinds());
        }
        if (!filter.server().isEmpty()) {
            conditions.addAnyOf("e.server_id", serverIds(filter));
        }
        if (!filter.check().isEmpty()) {
            conditions.addAnyOf("e.check_id", checkIds(side, filter));
        }
        return conditions;
    }

    // names are compared here, since LOWER() of a database may only know the letters A to Z
    private List<Integer> serverIds(EntryFilter filter) throws SQLException {
        return ids("SELECT id, name FROM rooklogs_server", result -> filter.matchesServer(result.getString("name")));
    }

    private List<Integer> checkIds(Side side, EntryFilter filter) throws SQLException {
        String sql = "SELECT c.id, " + CHECK_COLUMNS + " FROM rooklogs_" + side.table() + "_check c";
        return ids(sql, result -> filter.matchesCheck(new Row(result, dialect).check()));
    }

    private List<Integer> ids(String sql, Mapper<Boolean> matches) throws SQLException {
        List<Optional<Integer>> ids = query(sql, new Conditions(), result ->
                matches.map(result) ? Optional.of(result.getInt("id")) : Optional.empty());
        return ids.stream().flatMap(Optional::stream).toList();
    }

    private String selectNewest(Side side, Table table, Conditions conditions, int limit) {
        return "SELECT e.*, s.name AS server_name, " + CHECK_COLUMNS + from(side, table)
                + " JOIN rooklogs_server s ON s.id = e.server_id" + joinCheck(side) + conditions.sql()
                + " ORDER BY e.created_at DESC, e.id DESC LIMIT " + limit;
    }

    private String from(Side side, Table table) {
        return " FROM " + table.of(side) + " e" + dialect.byPrimaryKey();
    }

    private static String joinCheck(Side side) {
        return " LEFT JOIN rooklogs_" + side.table() + "_check c ON c.id = e.check_id";
    }

    private <T> List<T> query(String sql, Conditions conditions, Mapper<T> mapper) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            conditions.bind(statement, dialect);
            return timeLimit.run(statement, () -> {
                List<T> rows = new ArrayList<>();
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        rows.add(mapper.map(result));
                    }
                }
                return rows;
            });
        }
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
