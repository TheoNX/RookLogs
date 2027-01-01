package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.config.KeepConfig;
import io.github.theonx.rooklogs.database.Connections;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.database.DatabaseState;
import io.github.theonx.rooklogs.database.DatabaseType;
import io.github.theonx.rooklogs.database.Failure;
import io.github.theonx.rooklogs.database.write.EntryImport;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.polar.PolarLogsRows.Step;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Copies the history of PolarLogs, which is only read. */
public final class PolarLogsImport implements AutoCloseable {

    /** What the one who started it is told. */
    public interface Listener {
        void started();

        void progress(long done, long total);

        void finished(long imported, long total);

        void failed(String reason);
    }

    private static final int PORT = 3306;
    // what is newer may still wait to be written by RookLogs, and would then be there twice
    private static final long NEWEST = Duration.ofSeconds(15).toMillis();
    private static final long PROGRESS_NANOS = Duration.ofSeconds(5).toNanos();

    private final Path config;
    private final Database database;
    private final KeepConfig keep;
    private final AtomicBoolean isRunning = new AtomicBoolean();
    private volatile boolean isClosed;

    public PolarLogsImport(Path pluginsFolder, Database database, KeepConfig keep) {
        this.config = pluginsFolder.resolve(PolarLogs.NAME).resolve("config.yml");
        this.database = database;
        this.keep = keep;
    }

    /** False if one is running already. */
    public boolean start(Listener listener) {
        if (!isRunning.compareAndSet(false, true)) {
            return false;
        }
        Thread.ofPlatform().name("RookLogs import").daemon().start(() -> {
            try {
                run(listener);
            } finally {
                isRunning.set(false);
            }
        });
        return true;
    }

    boolean isIdle() {
        return !isRunning.get();
    }

    private void run(Listener listener) {
        listener.started();
        if (database.state() != DatabaseState.READY) {
            listener.failed("RookLogs does not write to its database now, see /ac logs status");
            return;
        }
        DatabaseConfig source;
        try {
            source = source();
        } catch (IOException | InvalidConfigurationException _) {
            listener.failed("there is no readable " + config);
            return;
        }
        try (Connection connection = new Connections(source, null).open();
                EntryImport entries = database.openImport()) {
            copy(new PolarLogsRows(connection), entries, listener);
        } catch (SQLException | RuntimeException failure) {
            listener.failed(Failure.reason(source, failure));
        }
    }

    private DatabaseConfig source() throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(config.toFile());
        ConfigurationSection section = yaml.getConfigurationSection("logs.database");
        if (section == null) {
            throw new InvalidConfigurationException();
        }
        return new DatabaseConfig(
                DatabaseType.MYSQL,
                section.getString("sql_host", ""),
                section.getInt("sql_port", PORT),
                section.getString("sql_database", ""),
                section.getString("sql_username", ""),
                section.getString("sql_password", ""),
                section.getBoolean("use_ssl"));
    }

    private void copy(PolarLogsRows rows, EntryImport entries, Listener listener) throws SQLException {
        List<String> tables = rows.tables();
        long total = 0;
        for (String table : tables) {
            total += rows.count(table);
        }
        long done = 0;
        long imported = 0;
        long lastProgress = System.nanoTime();
        for (String table : tables) {
            Step step = rows.after(0, table);
            while (step.read() > 0 && !isClosed) {
                imported += entries.store(PolarLogsRows.server(table), kept(step.entries()));
                done += step.read();
                if (System.nanoTime() - lastProgress >= PROGRESS_NANOS) {
                    lastProgress = System.nanoTime();
                    listener.progress(done, total);
                }
                step = rows.after(step.lastId(), table);
            }
        }
        if (!isClosed) {
            listener.finished(imported, done);
        }
    }

    private List<Entry> kept(List<Entry> entries) {
        long now = System.currentTimeMillis();
        long oldestFlag = keep.flagsForever() ? 0 : keep.oldestFlag(now);
        long oldestPunishment = keep.punishmentsForever() ? 0 : keep.oldestPunishment(now);
        return entries.stream()
                .filter(entry -> entry.createdAt() <= now - NEWEST)
                .filter(entry -> entry.createdAt() >= (entry instanceof Punishment ? oldestPunishment : oldestFlag))
                .toList();
    }

    @Override
    public void close() {
        isClosed = true;
    }
}
