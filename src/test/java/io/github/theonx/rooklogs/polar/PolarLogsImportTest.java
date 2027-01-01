package io.github.theonx.rooklogs.polar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.database.DatabaseState;
import io.github.theonx.rooklogs.database.DatabaseType;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.Server;
import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Side;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("docker")
@Execution(ExecutionMode.CONCURRENT)
class PolarLogsImportTest {

    private static final int MANY = 1_200;
    private static final long NOW = System.currentTimeMillis() / 1_000 * 1_000;

    private static final class Result implements PolarLogsImport.Listener {

        private final CompletableFuture<String> end = new CompletableFuture<>();

        @Override
        public void started() {}

        @Override
        public void progress(long done, long total) {}

        @Override
        public void finished(long imported, long total) {
            end.complete(imported + " of " + total);
        }

        @Override
        public void failed(String reason) {
            end.complete(reason);
        }
    }

    @TempDir
    Path folder;

    private Path sqlite;

    @ParameterizedTest(name = "{1}")
    @CsvSource({"MARIADB, mariadb:10.6", "MARIADB, mariadb:latest", "MYSQL, mysql:8.0", "MYSQL, mysql:8.4"})
    void everyRowOnceAlsoWhenRunTwice(DatabaseType type, String image) throws Exception {
        try (Server server = Server.start(type, image)) {
            try (Connection connection = server.connections().open()) {
                fill(connection);
            }
            writeConfig(server.config());
            for (DatabaseConfig target : List.of(DatabaseConfig.sqlite(), server.config())) {
                sqlite = folder.resolve("rooklogs.db");
                into(target);
            }
        }
    }

    private void into(DatabaseConfig target) throws Exception {
        List<String> errors = new ArrayList<>();
        Config config = Entries.config(target, 30);
        try (Database database = new Database(config, sqlite, () -> "Lobby", new Log(_ -> {}, errors::add))) {
            database.start();
            until(() -> database.state() == DatabaseState.READY);
            // what RookLogs saw itself, a moment before PolarLogs wrote it
            database.add(live(NOW - 20_400), Duration.ofSeconds(1));
            until(() -> database.waiting() == 0);

            try (PolarLogsImport polarLogs = new PolarLogsImport(folder, database, config.keep())) {
                assertEquals(MANY + 4 + " of " + (MANY + 9), run(polarLogs));
                assertEquals("0 of " + (MANY + 9), run(polarLogs));
            }
            check(database);
        }
        assertEquals(List.of(), errors);
    }

    private static Flag live(long time) {
        return new Flag(
                Side.POLAR, UUID.randomUUID(), Entries.player(1), "Steve", time, PolarChecks.local("REACH", "Reach"),
                Flag.Kind.DETECTION, 3.0, 1, true, "", "live", Client.UNKNOWN);
    }

    private static String run(PolarLogsImport polarLogs) throws Exception {
        Result result = new Result();
        assertTrue(polarLogs.start(result));
        String end = result.end.get(30, TimeUnit.SECONDS);
        until(polarLogs::isIdle);
        return end;
    }

    private static void check(Database database) throws SQLException {
        try (var reader = database.openReader()) {
            var player = reader.player(Entries.player(1)).orElseThrow();
            assertEquals("Steve", player.name());
            List<Long> times = reader.newest(player, Side.POLAR, EntryFilter.NONE, 10).stream()
                    .map(stored -> stored.entry().createdAt()).toList();
            assertEquals(
                    List.of(NOW - 20_400, NOW - 89_000, NOW - 90_000, NOW - 3_600_000, NOW - Duration.ofDays(400).toMillis()),
                    times);
            assertFalse(reader.hasEntries(Side.ROOK));
        }
    }

    private static void fill(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET time_zone = '+05:00'");
            for (String table : List.of("polar_logs_global", "polar_logs_practice_1")) {
                statement.execute("CREATE TABLE " + table + " (id INT AUTO_INCREMENT PRIMARY KEY, type VARCHAR(255),"
                        + " player_name VARCHAR(16), player_uuid VARCHAR(36), player_version VARCHAR(20),"
                        + " player_latency INT, player_brand VARCHAR(64), vl DOUBLE, check_type VARCHAR(64),"
                        + " check_name VARCHAR(64), details VARCHAR(1024), punishment_type VARCHAR(16),"
                        + " punishment_reason VARCHAR(64), timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            }
            statement.execute("CREATE TABLE polarXlogsXother (id INT)");
            String steve = "'Steve', '" + Entries.player(1) + "'";
            flag(statement, "'detection', " + steve + ", 3, 'REACH', 'Reach'", NOW - 20_000);
            flag(statement, "'detection', " + steve + ", 3, 'REACH', 'Reach'", NOW - 90_000);
            flag(statement, "'detection', " + steve + ", 3, 'REACH', 'Reach'", NOW - 89_000);
            flag(statement, "'cloud_detection', 'OldName', '" + Entries.player(1) + "', NULL, 'SCAFFOLD', NULL",
                    NOW - 3_600_000);
            flag(statement, "'detection', " + steve + ", 3, 'REACH', 'Reach'", NOW - Duration.ofDays(40).toMillis());
            flag(statement, "'detection', 'Broken', 'no uuid', 3, 'REACH', 'Reach'", NOW);
            flag(statement, "'other', " + steve + ", 3, 'REACH', 'Reach'", NOW);
            flag(statement, "NULL, " + steve + ", 3, 'REACH', 'Reach'", NOW);
            statement.execute("INSERT INTO polar_logs_global (type, player_name, player_uuid, punishment_type,"
                    + " punishment_reason, timestamp) VALUES ('punishment', " + steve + ", 'BAN', '§cCheating',"
                    + " FROM_UNIXTIME(" + (NOW - Duration.ofDays(400).toMillis()) / 1_000 + "))");
            StringBuilder many = new StringBuilder("INSERT INTO polar_logs_practice_1"
                    + " (type, player_name, player_uuid, vl, check_type, check_name, timestamp) VALUES ");
            for (int row = 0; row < MANY; row++) {
                many.append(row == 0 ? "" : ",").append("('mitigation', 'Player', '").append(Entries.player(row + 10))
                        .append("', 6, 'MOVEMENT', 'Speed', FROM_UNIXTIME(").append(NOW / 1_000 - 60).append("))");
            }
            statement.execute(many.toString());
        }
    }

    private static void flag(Statement statement, String values, long time) throws SQLException {
        statement.execute("INSERT INTO polar_logs_global (type, player_name, player_uuid, vl, check_type, check_name,"
                + " timestamp) VALUES (" + values + ", FROM_UNIXTIME(" + time / 1_000 + "))");
    }

    private void writeConfig(DatabaseConfig source) throws Exception {
        Files.createDirectories(folder.resolve("PolarLogs"));
        Files.writeString(folder.resolve("PolarLogs/config.yml"), """
                logs:
                  database:
                    sql_host: '%s'
                    sql_port: %d
                    sql_database: '%s'
                    sql_username: '%s'
                    sql_password: '%s'
                    use_ssl: false
                """.formatted(source.host(), source.port(), source.database(), source.username(), source.password()));
    }

    private static void until(BooleanSupplier done) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (!done.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "it took too long");
            Thread.sleep(5);
        }
    }
}
