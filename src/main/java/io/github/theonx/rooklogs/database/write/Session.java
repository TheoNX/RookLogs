package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.database.SqlErrors;
import io.github.theonx.rooklogs.entry.Entry;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;

/** The writer's connection, from when it is ready for entries until it is lost. */
final class Session {

    private static final int PING_SECONDS = 5;
    private static final long PING_INTERVAL_NANOS = Duration.ofSeconds(30).toNanos();

    private final Connection connection;
    private final EntryStore store;
    private final Cleaning cleaning;
    private final Losses losses;
    private long lastPing = System.nanoTime();

    Session(Connection connection, Dialect dialect, Cleaning cleaning, Losses losses) {
        this.connection = connection;
        this.store = new EntryStore(connection, dialect);
        this.cleaning = cleaning;
        this.losses = losses;
    }

    // databases and firewalls end a connection that is idle for long
    boolean isAlive() throws SQLException {
        if (System.nanoTime() - lastPing < PING_INTERVAL_NANOS) {
            return true;
        }
        lastPing = System.nanoTime();
        return connection.isValid(PING_SECONDS);
    }

    void store(String server, List<Entry> entries) throws SQLException {
        try {
            store.store(server, entries);
        } catch (SQLException failure) {
            if (!SqlErrors.isBadData(failure)) {
                throw failure;
            }
            storeWithoutBadOnes(server, entries, failure);
        }
    }

    private void storeWithoutBadOnes(String server, List<Entry> entries, SQLException failure)
            throws SQLException {
        if (entries.size() == 1) {
            losses.rejected(entries.getFirst(), failure);
            return;
        }
        int half = entries.size() / 2;
        store(server, entries.subList(0, half));
        store(server, entries.subList(half, entries.size()));
    }

    void deleteOldEntries() throws SQLException {
        cleaning.step(connection, System.currentTimeMillis());
    }

    void close() {
        cleaning.connectionLost();
        closeQuietly(connection);
    }

    static void closeQuietly(Connection connection) {
        try {
            connection.close();
        } catch (SQLException _) {
            // it was lost already
        }
    }
}
