package io.github.theonx.rooklogs.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class Outages {

    private static final int ENTRIES = 4_000;
    private static final Duration RECOVERY = Duration.ofSeconds(60);

    private Outages() {}

    static void aCrashLosesNothing(Server server) throws Exception {
        empty(server);
        List<String> info = new CopyOnWriteArrayList<>();
        List<String> errors = new CopyOnWriteArrayList<>();
        Config config = Entries.config(server.config(), 90);
        Log log = new Log(info::add, errors::add);
        try (Database first = new Database(config, null, () -> "first", log);
                Database second = new Database(config, null, () -> "second", log);
                ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            first.start();
            second.start();
            List<Future<Void>> adding = List.of(
                    threads.submit(() -> addAll(first)), threads.submit(() -> addAll(second)));
            Thread.sleep(1_500);
            server.crashFor(Duration.ofSeconds(1));
            for (Future<Void> each : adding) {
                each.get();
            }
            awaitRecovery(server);
        }
        assertEquals(2 * ENTRIES, flags(server), () -> info + " " + errors);
        assertEquals(4, info.size(), info::toString);
        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().allMatch(line -> line.endsWith(", retrying")), errors::toString);
    }

    private static Void addAll(Database database) throws InterruptedException {
        for (int i = 0; i < ENTRIES; i++) {
            database.add(Entries.flag(Side.ROOK, i % 50, System.currentTimeMillis()), Duration.ZERO);
            if (i % 2 == 0) {
                Thread.sleep(1);
            }
        }
        return null;
    }

    private static void awaitRecovery(Server server) throws InterruptedException {
        long end = System.nanoTime() + RECOVERY.toNanos();
        while (System.nanoTime() < end) {
            try {
                if (flags(server) >= 2 * ENTRIES) {
                    return;
                }
            } catch (SQLException starting) {
                // not back yet
            }
            Thread.sleep(500);
        }
    }

    private static void empty(Server server) throws SQLException {
        try (Connection connection = server.connections().open()) {
            Tables.execute(connection, "DELETE FROM rooklogs_rook_flag");
        }
    }

    private static int flags(Server server) throws SQLException {
        try (Connection connection = server.connections().open()) {
            return Tables.number(connection, "SELECT COUNT(*) FROM rooklogs_rook_flag");
        }
    }

    static String onlyLine(DatabaseConfig config) throws InterruptedException {
        List<String> lines = new CopyOnWriteArrayList<>();
        Log log = new Log(lines::add, lines::add);
        try (Database database = new Database(Entries.config(config, 90), null, () -> "first", log)) {
            database.start();
            Thread.sleep(3_500);
            assertEquals(DatabaseState.CONNECTING, database.state());
        }
        assertEquals(1, lines.size(), lines::toString);
        assertFalse(lines.getFirst().contains(config.password()));
        return lines.getFirst();
    }
}
