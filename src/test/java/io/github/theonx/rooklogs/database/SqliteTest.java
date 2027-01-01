package io.github.theonx.rooklogs.database;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.database.read.TimeLimitCheck;
import io.github.theonx.rooklogs.database.write.StoreChecks;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Side;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteTest {

    @TempDir
    Path folder;

    private Path file;
    private Connections sqlite;

    @BeforeEach
    void open() {
        file = folder.resolve("a file with spaces.db");
        sqlite = new Connections(DatabaseConfig.sqlite(), file);
    }

    @Test
    void theTablesAreCreatedTwice() throws SQLException {
        Tables.runTwice(sqlite);
        Tables.upperAndLowerCaseDiffer(sqlite);
    }

    @Test
    void aNewerRookLogsStopsAnOlderOneOnlyWhereItHasTo() throws SQLException {
        Tables.aNewerVersion(sqlite);
    }

    @Test
    void entriesAreStoredAndRead() throws Exception {
        Tables.runTwice(sqlite);
        StoreChecks.run(sqlite, DatabaseType.SQLITE);
        TimeLimitCheck.run(sqlite);
    }

    @Test
    void whatIsQueuedIsWrittenOnStop() throws SQLException {
        List<String> errors = new CopyOnWriteArrayList<>();
        try (Database database = database(errors)) {
            database.start();
            addFlags(database, 3_000);
        }
        assertEquals(3_000, flags());
        assertEquals(List.of(), errors);
    }

    @Test
    void whatIsFlaggedWhileTheServerStopsIsNoError() throws Exception {
        List<String> errors = new CopyOnWriteArrayList<>();
        AtomicBoolean isStopped = new AtomicBoolean();
        Database database = database(errors);
        database.start();
        addFlags(database, 3_000);
        Thread anticheat = Thread.ofPlatform().start(() -> {
            while (!isStopped.get()) {
                database.add(Entries.flag(Side.POLAR, 1, System.nanoTime()), Duration.ZERO);
                LockSupport.parkNanos(100_000);
            }
        });
        database.close();
        isStopped.set(true);
        anticheat.join();
        assertEquals(List.of(), errors);
    }

    @Test
    void droppedEntriesAreLogged() throws SQLException {
        List<String> lines = new CopyOnWriteArrayList<>();
        Config config = Entries.config(DatabaseConfig.sqlite(), 90);
        try (Database database = new Database(config, file, () -> "Lobby", new Log(lines::add, lines::add))) {
            addFlags(database, 50_010);
            database.start();
        }
        assertEquals(50_000, flags());
        assertEquals(List.of("Connected to SQLite, 10 entries were dropped"), lines);
    }

    @Test
    void aRenamedServerIsStoredWithItsNewName() throws Exception {
        AtomicReference<String> name = new AtomicReference<>("%server_name%");
        Config config = Entries.config(DatabaseConfig.sqlite(), 90);
        try (Database database = new Database(config, file, name::get, new Log(line -> {}, line -> {}))) {
            database.start();
            while (database.state() != DatabaseState.READY) {
                Thread.sleep(10);
            }
            name.set("Lobby");
            addFlags(database, 1);
        }
        try (Connection connection = sqlite.open()) {
            assertEquals(1, Tables.number(connection, "SELECT COUNT(*) FROM rooklogs_rook_flag f"
                    + " JOIN rooklogs_server s ON s.id = f.server_id WHERE s.name = 'Lobby'"));
        }
    }

    @Test
    void aLockedFileLosesNothing() throws Exception {
        List<String> errors = new CopyOnWriteArrayList<>();
        Tables.runTwice(sqlite);
        try (Database database = database(errors); Connection other = sqlite.open()) {
            database.start();
            Tables.execute(other, "BEGIN IMMEDIATE");
            addFlags(database, 100);
            Thread.sleep(6_000);
            assertEquals(100, database.waiting());
            Tables.execute(other, "COMMIT");
        }
        assertEquals(100, flags());
        assertEquals(List.of(), errors);
    }

    @Test
    void aFileIsSplitIntoItsStatements() {
        assertEquals(
                List.of("CREATE TABLE a (\n    b INT\n)", "DROP TABLE c"),
                Migrations.statements("-- a; comment\nCREATE TABLE a (\n    b INT\n);\n\nDROP TABLE c;\n"));
    }

    private Database database(List<String> errors) {
        Config config = Entries.config(DatabaseConfig.sqlite(), 90);
        return new Database(config, file, () -> "Lobby", new Log(line -> {}, errors::add));
    }

    private static void addFlags(Database database, int count) {
        for (int i = 0; i < count; i++) {
            database.add(Entries.flag(Side.ROOK, i % 50, System.currentTimeMillis()), Duration.ZERO);
        }
    }

    private int flags() throws SQLException {
        try (Connection connection = sqlite.open()) {
            return Tables.number(connection, "SELECT COUNT(*) FROM rooklogs_rook_flag");
        }
    }
}
