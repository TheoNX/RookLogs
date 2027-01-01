package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.database.Failure;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.entry.Entry;
import java.sql.SQLException;
import java.time.Duration;

/** Logs every entry that is not stored, once. */
final class Losses {

    private static final long INTERVAL_NANOS = Duration.ofMinutes(1).toNanos();

    private final EntryQueue queue;
    private final DatabaseConfig config;
    private final Log log;
    private volatile long logged;
    private long lastLine = System.nanoTime() - INTERVAL_NANOS;

    Losses(EntryQueue queue, DatabaseConfig config, Log log) {
        this.queue = queue;
        this.config = config;
        this.log = log;
    }

    void rejected(Entry entry, SQLException failure) {
        String reason = Failure.reason(config, failure);
        log.error().accept("Failed to store an entry of " + entry.playerName() + ": " + reason);
    }

    void logDropped() {
        if (queue.dropped() == logged || System.nanoTime() - lastLine < INTERVAL_NANOS) {
            return;
        }
        lastLine = System.nanoTime();
        log.error().accept("Failed to store " + takeDropped() + " entries: too many are waiting");
    }

    long takeDropped() {
        return takeDropped(queue.dropped());
    }

    long takeDropped(long dropped) {
        long isNew = Math.max(0, dropped - logged);
        logged = Math.max(dropped, logged);
        return isNew;
    }
}
