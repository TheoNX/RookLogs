package io.github.theonx.rooklogs.database.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.KeepConfig;
import io.github.theonx.rooklogs.database.Connections;
import io.github.theonx.rooklogs.database.DatabaseType;
import io.github.theonx.rooklogs.database.Dialect.Lock;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.SqlErrors;
import io.github.theonx.rooklogs.database.Tables;
import io.github.theonx.rooklogs.database.read.CheckCount;
import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.database.read.EntryReader;
import io.github.theonx.rooklogs.database.read.SideCount;
import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.database.read.StoredPlayer;
import io.github.theonx.rooklogs.database.read.TimeLimit;
import io.github.theonx.rooklogs.database.WebhookLimits;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

public final class StoreChecks {

    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final Check FLY = new Check("move.fly", "check", "Fly 100%_!");

    private final Connections connections;

    private StoreChecks(Connections connections) {
        this.connections = connections;
    }

    public static void run(Connections connections, DatabaseType type) throws Exception {
        StoreChecks checks = new StoreChecks(connections);
        checks.everythingIsReadAsItWasWritten();
        checks.theNewestNameStays();
        checks.aCheckGetsItsNewName();
        checks.theListIsFilteredAndSorted();
        checks.oldEntriesAreDeletedByOneServer();
        checks.onlyTheBadEntryIsDropped(type);
        checks.aWebhookHasOneLimit();
    }

    private void aWebhookHasOneLimit() throws SQLException {
        WebhookLimits limits = new WebhookLimits(connections);
        long webhook = 1_234_567_890_123_456_789L;
        limits.save(webhook, new WebhookLimits.Limit(50, 1));
        limits.save(webhook, new WebhookLimits.Limit(20, 2));
        assertEquals(new WebhookLimits.Limit(20, 2), limits.find(webhook).orElseThrow());
        assertTrue(limits.find(1).isEmpty());
    }

    private void store(Entry... entries) throws SQLException {
        try (Connection connection = connections.open()) {
            new EntryStore(connection, connections.dialect()).store("Lobby", List.of(entries));
        }
    }

    private int count(String table) throws SQLException {
        try (Connection connection = connections.open()) {
            return Tables.number(connection, "SELECT COUNT(*) FROM rooklogs_" + table);
        }
    }

    private EntryReader reader() throws SQLException {
        return new EntryReader(connections.open(), connections.dialect(), new TimeLimit(Duration.ofSeconds(5)));
    }

    private void everythingIsReadAsItWasWritten() throws SQLException {
        try (EntryReader reader = reader()) {
            assertFalse(reader.hasEntries(Side.POLAR));
        }
        Flag flag = new Flag(
                Side.POLAR, UUID.randomUUID(), Entries.player(1), "Player1", 5, Entries.REACH, Flag.Kind.MITIGATION,
                0.1, 7, false, "reason", "it's 😀 \\ \"%", new Client("1.21.11", "'; DROP TABLE x", 0));
        Entry ban = Entries.ban(Side.POLAR, 1, 5);
        store(flag, ban);
        store(flag, ban);
        try (EntryReader reader = reader()) {
            StoredPlayer player = reader.players("PLAYER1").getFirst();
            assertEquals(player, reader.player(Entries.player(1)).orElseThrow());
            assertEquals(
                    List.of(new StoredEntry(ban, "Lobby"), new StoredEntry(flag, "Lobby")),
                    reader.newest(player, Side.POLAR, EntryFilter.NONE, 10));
            assertTrue(reader.newest(player, Side.ROOK, EntryFilter.NONE, 10).isEmpty());
            assertTrue(reader.hasEntries(Side.POLAR));
            assertTrue(reader.players("nobody").isEmpty());
        }
    }

    private void theNewestNameStays() throws SQLException {
        store(named("New", 200));
        store(named("Old", 100));
        try (EntryReader reader = reader()) {
            assertEquals(new StoredPlayer(Entries.player(2), "New", 200), reader.players("new").getFirst());
            assertTrue(reader.players("old").isEmpty());
        }
    }

    private void aCheckGetsItsNewName() throws SQLException {
        store(Entries.hidden(Side.ROOK, 6, 1, new Check("move.glide", "check", "Glide")));
        store(Entries.hidden(Side.ROOK, 6, 2, new Check("move.glide", "check", "Überflug")));
        try (EntryReader reader = reader()) {
            StoredPlayer player = reader.players("player6").getFirst();
            assertEquals(2, times(reader, player, filter("üBERflug", "", Set.of(), null, null), 10).size());
        }
    }

    private static Flag named(String name, long time) {
        return new Flag(
                Side.ROOK, UUID.randomUUID(), Entries.player(2), name, time, Entries.REACH, Flag.Kind.FLAG, 1.0, 1,
                true, "", "", Client.UNKNOWN);
    }

    private void theListIsFilteredAndSorted() throws SQLException {
        store(
                Entries.flag(Side.ROOK, 3, 10),
                Entries.hidden(Side.ROOK, 3, 20, FLY),
                Entries.flag(Side.ROOK, 3, 30),
                Entries.ban(Side.ROOK, 3, 30));
        try (EntryReader reader = reader()) {
            StoredPlayer player = reader.players("player3").getFirst();
            assertEquals(List.of(30L, 30L, 20L, 10L), times(reader, player, EntryFilter.NONE, 10));
            assertEquals(List.of(30L, 30L), times(reader, player, EntryFilter.NONE, 2));
            assertEquals(List.of(20L), times(reader, player, filter("fly 100%_!", "", Set.of(), null, null), 10));
            store(Entries.hidden(Side.ROOK, 7, 1, new Check("a", "check", "Speed")));
            store(Entries.hidden(Side.ROOK, 7, 2, new Check("b", "check", "Speed Air")));
            StoredPlayer fast = reader.players("player7").getFirst();
            Check speed = new Check("a", "check", "any name");
            String exactly = EntryFilter.exactly(speed);
            assertEquals(List.of(1L), times(reader, fast, filter(exactly, "", Set.of(), null, null), 10));
            assertEquals(new SideCount(0, 0, 0), reader.count(fast, Side.POLAR, filter(exactly, "", Set.of(), null, null)));
            assertEquals(List.of(2L, 1L), times(reader, fast, filter("spee", "", Set.of(), null, null), 10));
            assertTrue(times(reader, player, filter("f_y", "", Set.of(), null, null), 10).isEmpty());
            assertEquals(4, times(reader, player, filter("", "LOBBY", Set.of(), null, null), 10).size());
            assertTrue(times(reader, player, filter("", "other", Set.of(), null, null), 10).isEmpty());
            assertEquals(List.of(30L), times(reader, player, filter("", "", Set.of("ban"), null, null), 10));
            assertEquals(List.of(20L), times(reader, player, filter("", "", Set.of(), 11L, 30L), 10));
            EntryFilter alerted = new EntryFilter("", "", Set.of(), null, null, null, true);
            assertEquals(List.of(30L, 30L, 10L), times(reader, player, alerted, 10));
            EntryFilter level = new EntryFilter("", "", Set.of(), 1.5, null, null, false);
            assertEquals(List.of(30L, 10L), times(reader, player, level, 10));
            assertEquals(new SideCount(2, 3, 1), reader.count(player, Side.ROOK, alerted));
            assertEquals(new SideCount(0, 0, 0), reader.count(player, Side.POLAR, EntryFilter.NONE));
            assertEquals(
                    List.of(new CheckCount(FLY, 3, 20), new CheckCount(Entries.REACH, 2, 30)),
                    reader.checks(player, Side.ROOK, EntryFilter.NONE));
        }
    }

    private static EntryFilter filter(String check, String server, Set<String> kinds, Long from, Long until) {
        return new EntryFilter(check, server, kinds, null, from, until, false);
    }

    private static List<Long> times(EntryReader reader, StoredPlayer player, EntryFilter filter, int limit)
            throws SQLException {
        return reader.newest(player, Side.ROOK, filter, limit).stream()
                .map(stored -> stored.entry().createdAt())
                .toList();
    }

    private void oldEntriesAreDeletedByOneServer() throws SQLException {
        long now = 1_000 * DAY;
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < 2_500; i++) {
            entries.add(Entries.flag(Side.POLAR, 4, now - 91 * DAY + i / 2));
        }
        entries.add(Entries.flag(Side.POLAR, 4, now - 89 * DAY));
        store(entries.toArray(Entry[]::new));
        int punishments = count("polar_punishment");
        try (Connection first = connections.open(); Connection second = connections.open()) {
            if (first.getMetaData().getDatabaseProductName().equals("SQLite")) {
                clean(first, now);
            } else {
                assertTrue(connections.dialect().lock(first, Lock.CLEANING));
                clean(second, now);
                assertEquals(2_502, count("polar_flag"));
                connections.dialect().unlock(first, Lock.CLEANING);
                clean(second, now);
                assertTrue(connections.dialect().lock(first, Lock.CLEANING));
            }
        }
        assertEquals(1, count("polar_flag"));
        assertEquals(punishments, count("polar_punishment"));
    }

    private void clean(Connection connection, long now) throws SQLException {
        Cleaning cleaning = new Cleaning(new KeepConfig(90, 0), connections.dialect());
        for (int step = 0; step < 10; step++) {
            cleaning.step(connection, now);
        }
    }

    private void onlyTheBadEntryIsDropped(DatabaseType type) throws Exception {
        try (Connection connection = connections.open()) {
            Tables.execute(connection, "DELETE FROM rooklogs_rook_flag");
            Tables.execute(connection, "UPDATE rooklogs_polar_flag SET client_brand = ''");
            Tables.execute(connection, refuseLongBrands(type));
        }
        Flag bad = new Flag(
                Side.ROOK, UUID.randomUUID(), Entries.player(5), "Bad", 1, Entries.REACH, Flag.Kind.FLAG, 1.0, 1,
                true, "", "", new Client("", "longer than ten", 1));
        SQLException refused = assertThrows(SQLException.class, () -> store(bad));
        assertTrue(SqlErrors.isBadData(refused), refused::toString);

        EntryQueue queue = new EntryQueue(1_000, 10);
        for (int i = 0; i < 20; i++) {
            queue.add(i == 13 ? bad : Entries.flag(Side.ROOK, i, 1), 0);
        }
        List<String> errors = new CopyOnWriteArrayList<>();
        Config config = Entries.config(connections.config(), 0);
        try (Writer writer = new Writer(config, connections, queue, () -> "x".repeat(70), new Log(line -> {}, errors::add))) {
            writer.start();
        }
        assertEquals(19, count("rook_flag"));
        assertEquals(1, errors.size(), errors::toString);
    }

    private static String refuseLongBrands(DatabaseType type) {
        return switch (type) {
            case SQLITE -> "CREATE TRIGGER brand BEFORE INSERT ON rooklogs_rook_flag"
                    + " WHEN LENGTH(NEW.client_brand) > 10 BEGIN SELECT RAISE(ABORT, 'too long'); END";
            case MARIADB, MYSQL -> "ALTER TABLE rooklogs_rook_flag MODIFY client_brand VARCHAR(10)";
            case POSTGRESQL -> "ALTER TABLE rooklogs_rook_flag ALTER COLUMN client_brand TYPE VARCHAR(10)";
        };
    }
}
