package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.config.KeepConfig;
import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.database.Dialect.Lock;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.OptionalLong;
import java.util.Queue;

/** Deletes old entries in small steps, so that writing goes on in between. */
final class Cleaning {

    private static final long INTERVAL_MILLIS = Duration.ofHours(1).toMillis();
    private static final int ROWS_PER_STEP = 1_000;

    private record Job(String table, long oldest) {}

    private final KeepConfig keep;
    private final Dialect dialect;
    private final Queue<Job> jobs = new ArrayDeque<>();
    private long nextStart;

    Cleaning(KeepConfig keep, Dialect dialect) {
        this.keep = keep;
        this.dialect = dialect;
    }

    void step(Connection connection, long now) throws SQLException {
        if (jobs.isEmpty() && !start(connection, now)) {
            return;
        }
        if (deleteSome(connection, jobs.element())) {
            return;
        }
        jobs.remove();
        if (jobs.isEmpty()) {
            dialect.unlock(connection, Lock.CLEANING);
        }
    }

    // the lock went with the connection
    void connectionLost() {
        jobs.clear();
    }

    private boolean start(Connection connection, long now) throws SQLException {
        if (now < nextStart || keep.flagsForever() && keep.punishmentsForever()) {
            return false;
        }
        nextStart = now + INTERVAL_MILLIS;
        if (!dialect.lock(connection, Lock.CLEANING)) {
            return false;
        }
        for (Side side : Side.values()) {
            if (!keep.flagsForever()) {
                jobs.add(new Job("rooklogs_" + side.table() + "_flag", keep.oldestFlag(now)));
            }
            if (!keep.punishmentsForever()) {
                jobs.add(new Job("rooklogs_" + side.table() + "_punishment", keep.oldestPunishment(now)));
            }
        }
        return true;
    }

    // no DELETE with a LIMIT works in all databases, so the time that ends a step is looked up first
    private boolean deleteSome(Connection connection, Job job) throws SQLException {
        OptionalLong end = endOfStep(connection, job);
        try (PreparedStatement delete =
                connection.prepareStatement("DELETE FROM " + job.table() + " WHERE created_at < ?")) {
            delete.setLong(1, end.isPresent() ? end.getAsLong() + 1 : job.oldest());
            delete.executeUpdate();
        }
        return end.isPresent();
    }

    private OptionalLong endOfStep(Connection connection, Job job) throws SQLException {
        String sql = "SELECT created_at FROM " + job.table()
                + " WHERE created_at < ? ORDER BY created_at LIMIT 1 OFFSET " + (ROWS_PER_STEP - 1);
        try (PreparedStatement select = connection.prepareStatement(sql)) {
            select.setLong(1, job.oldest());
            try (ResultSet result = select.executeQuery()) {
                return result.next() ? OptionalLong.of(result.getLong(1)) : OptionalLong.empty();
            }
        }
    }
}
