package io.github.theonx.rooklogs.database;

import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.database.read.EntryReader;
import io.github.theonx.rooklogs.database.read.TimeLimit;
import io.github.theonx.rooklogs.database.write.EntryImport;
import io.github.theonx.rooklogs.database.write.EntryQueue;
import io.github.theonx.rooklogs.database.write.Writer;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

public final class Database implements AutoCloseable {

    private static final int MAX_FLAGS = 50_000;
    private static final int MAX_PUNISHMENTS = 10_000;
    private static final Duration LONGEST_QUERY = Duration.ofSeconds(5);

    private final Connections connections;
    private final EntryQueue queue = new EntryQueue(MAX_FLAGS, MAX_PUNISHMENTS);
    private final TimeLimit timeLimit = new TimeLimit(LONGEST_QUERY);
    private final Writer writer;

    public Database(Config config, @Nullable Path sqliteFile, Supplier<String> serverName, Log log) {
        this.connections = new Connections(config.database(), sqliteFile);
        this.writer = new Writer(config, connections, queue, serverName, log);
    }

    public void start() {
        writer.start();
    }

    public DatabaseState state() {
        return writer.state();
    }

    public String place() {
        return connections.config().place();
    }

    public int waiting() {
        return writer.waiting();
    }

    public long dropped() {
        return queue.dropped();
    }

    public void add(Flag flag, Duration combine) {
        queue.add(flag, combine.toMillis());
    }

    public void add(Punishment punishment) {
        queue.add(punishment);
    }

    /** Blocks, so never call it on a thread of the server. */
    public EntryReader openReader() throws SQLException {
        return new EntryReader(connections.open(), connections.dialect(), timeLimit);
    }

    /** Blocks as well. */
    public EntryImport openImport() throws SQLException {
        return new EntryImport(connections.open(), connections.dialect());
    }

    public WebhookLimits webhookLimits() {
        return new WebhookLimits(connections);
    }

    @Override
    public void close() {
        writer.close();
        timeLimit.close();
    }
}
