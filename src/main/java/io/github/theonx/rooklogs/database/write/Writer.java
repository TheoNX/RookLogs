package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.database.Connections;
import io.github.theonx.rooklogs.database.DatabaseState;
import io.github.theonx.rooklogs.database.Failure;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.Migrations;
import io.github.theonx.rooklogs.database.SqlErrors;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Text;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Writes the queue on a thread of its own, and keeps what it holds until the database takes it. */
public final class Writer implements AutoCloseable {

    private static final int BATCH = 500;
    private static final int MAX_SERVER_NAME = 64;
    private static final int QUIET_CONFLICTS = 5;
    private static final Duration PAUSE = Duration.ofMillis(250);
    private static final Duration STOP = Duration.ofSeconds(5);

    private final DatabaseConfig config;
    private final Connections connections;
    private final Migrations migrations;
    private final EntryQueue queue;
    private final Supplier<String> serverName;
    private final Cleaning cleaning;
    private final Losses losses;
    private final Log log;
    private final Thread thread;
    private final CountDownLatch stopping = new CountDownLatch(1);

    private volatile DatabaseState state = DatabaseState.CONNECTING;
    private volatile List<Entry> batch = List.of();
    private volatile long stopDeadline;

    private @Nullable Session session;
    private @Nullable Outage outage;
    private int conflicts;

    public Writer(Config config, Connections connections, EntryQueue queue, Supplier<String> serverName, Log log) {
        this.config = config.database();
        this.connections = connections;
        this.migrations = new Migrations(connections.dialect());
        this.queue = queue;
        this.serverName = () -> Text.clean(serverName.get(), MAX_SERVER_NAME);
        this.cleaning = new Cleaning(config.keep(), connections.dialect());
        this.losses = new Losses(queue, config.database(), log);
        this.log = log;
        this.thread = Thread.ofPlatform().name("RookLogs database").daemon().unstarted(this::run);
    }

    public void start() {
        thread.start();
    }

    public DatabaseState state() {
        return state;
    }

    private void run() {
        while (!isDone()) {
            try {
                work();
            } catch (SQLException | RuntimeException | LinkageError failure) {
                failed(failure);
            }
        }
        disconnect();
        if (state != DatabaseState.TOO_OLD) {
            state = DatabaseState.CLOSED;
        }
    }

    private boolean isDone() {
        if (state == DatabaseState.TOO_OLD) {
            return true;
        }
        return isStopping() && (waiting() == 0 || System.nanoTime() - stopDeadline >= 0);
    }

    private void work() throws SQLException {
        if (session == null || !session.isAlive()) {
            disconnect();
            if (!connect()) {
                return;
            }
        }
        boolean hasMore = writeBatch();
        works();
        if (!hasMore && !isStopping()) {
            session.deleteOldEntries();
            pause(PAUSE);
        }
        conflicts = 0;
    }

    private boolean connect() throws SQLException {
        Connection connection = connections.open();
        try {
            if (migrations.run(connection) == Migrations.Access.WRITE) {
                session = new Session(connection, connections.dialect(), cleaning, losses);
                return true;
            }
        } finally {
            if (session == null) {
                Session.closeQuietly(connection);
            }
        }
        state = DatabaseState.TOO_OLD;
        queue.close();
        log.error().accept("Failed to use " + config.place() + ": a newer RookLogs changed its tables");
        return false;
    }

    private boolean writeBatch() throws SQLException {
        if (batch.isEmpty()) {
            batch = queue.take(BATCH, System.currentTimeMillis());
        }
        if (batch.isEmpty()) {
            return false;
        }
        boolean isFull = batch.size() == BATCH;
        session.store(serverName.get(), batch);
        batch = List.of();
        return isFull;
    }

    private void works() {
        if (state == DatabaseState.READY) {
            if (!isStopping()) {
                losses.logDropped();
            }
            return;
        }
        state = DatabaseState.READY;
        outage = null;
        long dropped = losses.takeDropped();
        log.info().accept("Connected to " + config.place()
                + (dropped == 0 ? "" : ", " + dropped + " entries were dropped"));
    }

    private void failed(Throwable failure) {
        if (session != null && isConflict(failure) && conflicts < QUIET_CONFLICTS) {
            conflicts++;
            pause(PAUSE);
            return;
        }
        String attempt = session == null ? "connect to " : "write to ";
        disconnect();
        state = DatabaseState.CONNECTING;
        if (outage == null) {
            outage = new Outage();
        }
        String reason = Failure.reason(config, failure);
        if (outage.isNewReason(reason)) {
            log.error().accept("Failed to " + attempt + config.place() + ": " + reason + ", retrying");
        }
        pause(outage.nextWait());
    }

    private static boolean isConflict(Throwable failure) {
        return failure instanceof SQLException error && SqlErrors.isConflict(error);
    }

    private void disconnect() {
        if (session != null) {
            session.close();
            session = null;
        }
    }

    private void pause(Duration duration) {
        try {
            if (isStopping()) {
                Thread.sleep(PAUSE);
            } else {
                stopping.await(duration.toMillis(), TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException _) {
            // nothing interrupts this thread, and it ends by isDone()
        }
    }

    private boolean isStopping() {
        return stopping.getCount() == 0;
    }

    public int waiting() {
        return batch.size() + queue.size();
    }

    @Override
    public void close() {
        // players are still online while the plugins stop, so flags go on after this
        long dropped = queue.dropped();
        queue.close();
        stopDeadline = System.nanoTime() + STOP.toNanos();
        stopping.countDown();
        try {
            thread.join(STOP.plus(PAUSE));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        long lost = waiting() + losses.takeDropped(dropped);
        if (lost > 0) {
            log.error().accept("Failed to store " + lost + " entries before the server stopped");
        }
    }
}
