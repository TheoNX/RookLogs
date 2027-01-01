package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Writes entries in one transaction. One that is there already is skipped, so a batch can be written again. */
final class EntryStore {

    private static final String FLAG_COLUMNS = "(player, created_at, id, server_id, check_id, kind, level, count,"
            + " alerted, reason, details, client_version, client_brand, ping)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ";
    private static final String PUNISHMENT_COLUMNS = "(player, created_at, id, server_id, check_id, kind, level,"
            + " reason, details, command, source, issued_by, duration, client_version, client_brand, ping)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ";

    private final Connection connection;
    private final Dialect dialect;
    private final Ids ids;

    EntryStore(Connection connection, Dialect dialect) {
        this.connection = connection;
        this.dialect = dialect;
        this.ids = new Ids(connection, dialect);
    }

    void store(String server, List<Entry> entries) throws SQLException {
        // before the transaction, as a rollback would take back an id that is already remembered
        int serverId = ids.server(server);
        findCheckIds(entries);
        connection.setAutoCommit(false);
        try {
            insertPlayers(entries);
            for (Side side : Side.values()) {
                insertFlags(serverId, side, only(Flag.class, side, entries));
                insertPunishments(serverId, side, only(Punishment.class, side, entries));
            }
            connection.commit();
        } catch (SQLException | RuntimeException failure) {
            rollbackAfter(failure);
            throw failure;
        }
        connection.setAutoCommit(true);
    }

    private void findCheckIds(List<Entry> entries) throws SQLException {
        for (Entry entry : entries) {
            checkId(entry.side(), entry.check());
        }
    }

    private void rollbackAfter(Exception failure) {
        try {
            connection.rollback();
            connection.setAutoCommit(true);
        } catch (SQLException lost) {
            failure.addSuppressed(lost);
        }
    }

    private void insertPlayers(List<Entry> entries) throws SQLException {
        String sql = "INSERT INTO rooklogs_player (uuid, name, name_lower, last_seen) VALUES (?, ?, ?, ?) "
                + dialect.updatePlayer();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Entry entry : newestOfEachPlayer(entries)) {
                new Parameters(statement, dialect)
                        .add(entry.player())
                        .add(entry.playerName())
                        .add(entry.playerName().toLowerCase(Locale.ROOT))
                        .add(entry.createdAt());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    // sorted, so that two servers lock the same players in the same order
    private static Collection<Entry> newestOfEachPlayer(List<Entry> entries) {
        SortedMap<UUID, Entry> newest = new TreeMap<>();
        for (Entry entry : entries) {
            newest.merge(entry.player(), entry, (a, b) -> a.createdAt() >= b.createdAt() ? a : b);
        }
        return newest.values();
    }

    private void insertFlags(int serverId, Side side, List<Flag> flags) throws SQLException {
        if (flags.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO rooklogs_" + side.table() + "_flag " + FLAG_COLUMNS + dialect.skipExisting();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Flag flag : flags) {
                Parameters parameters = start(statement, serverId, flag)
                        .add(flag.kind().stored())
                        .add(flag.level())
                        .add(flag.count())
                        .add(flag.alerted())
                        .add(flag.reason())
                        .add(flag.details());
                addClient(parameters, flag.client());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void insertPunishments(int serverId, Side side, List<Punishment> punishments)
            throws SQLException {
        if (punishments.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO rooklogs_" + side.table() + "_punishment " + PUNISHMENT_COLUMNS
                + dialect.skipExisting();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Punishment punishment : punishments) {
                Parameters parameters = start(statement, serverId, punishment)
                        .add(punishment.kind().stored())
                        .add(punishment.level())
                        .add(punishment.reason())
                        .add(punishment.details())
                        .add(punishment.command())
                        .add(punishment.source())
                        .add(punishment.issuedBy())
                        .add(punishment.durationMillis());
                addClient(parameters, punishment.client());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private Parameters start(PreparedStatement statement, int serverId, Entry entry) throws SQLException {
        return new Parameters(statement, dialect)
                .add(entry.player())
                .add(entry.createdAt())
                .add(entry.id())
                .add(serverId)
                .add(checkId(entry.side(), entry.check()));
    }

    private static void addClient(Parameters parameters, Client client) throws SQLException {
        parameters.add(client.version()).add(client.brand()).add(client.ping());
    }

    private @Nullable Integer checkId(Side side, @Nullable Check check) throws SQLException {
        return check == null ? null : (Integer) ids.check(side, check);
    }

    private static <T extends Entry> List<T> only(Class<T> type, Side side, List<Entry> entries) {
        return entries.stream()
                .filter(entry -> entry.side() == side)
                .filter(type::isInstance)
                .map(type::cast)
                .toList();
    }
}
