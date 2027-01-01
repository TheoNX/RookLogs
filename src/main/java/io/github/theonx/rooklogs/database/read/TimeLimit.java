package io.github.theonx.rooklogs.database.read;

import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Cancels a query that takes too long. SQLite's driver does not do so by setQueryTimeout. */
public final class TimeLimit implements AutoCloseable {

    @FunctionalInterface
    interface Query<T> {
        T run() throws SQLException;
    }

    private final Duration limit;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("RookLogs query limit").daemon().factory());

    public TimeLimit(Duration limit) {
        this.limit = limit;
    }

    <T> T run(Statement statement, Query<T> query) throws SQLException {
        Future<?> cancelling = timer.schedule(() -> cancel(statement), limit.toMillis(), TimeUnit.MILLISECONDS);
        try {
            return query.run();
        } finally {
            cancelling.cancel(false);
        }
    }

    private static void cancel(Statement statement) {
        try {
            statement.cancel();
        } catch (SQLException _) {
            // it ended by itself in the meantime
        }
    }

    @Override
    public void close() {
        timer.shutdownNow();
    }
}
