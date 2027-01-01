package io.github.theonx.rooklogs.database;

import io.github.theonx.rooklogs.database.Dialect.Lock;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** MariaDB and MySQL cannot roll back a CREATE TABLE, so every statement of a migration has to work twice. */
public final class Migrations {

    public enum Access {
        WRITE,
        TOO_OLD
    }

    record Migration(int version, String file, int writableFrom) {}

    // writableFrom is only raised where an older RookLogs would fail, not for a new table or a column with a default
    static final List<Migration> ALL = List.of(new Migration(1, "001-tables.sql", 1));

    private static final String VERSION_TABLE = "CREATE TABLE IF NOT EXISTS rooklogs_schema_version ("
            + "version INT NOT NULL PRIMARY KEY, writable_from INT NOT NULL, applied_at BIGINT NOT NULL)";

    private final Dialect dialect;
    private final List<Migration> migrations;

    public Migrations(Dialect dialect) {
        this(dialect, ALL);
    }

    Migrations(Dialect dialect, List<Migration> migrations) {
        this.dialect = dialect;
        this.migrations = migrations;
    }

    public Access run(Connection connection) throws SQLException {
        if (!dialect.lock(connection, Lock.MIGRATION)) {
            throw new SQLTimeoutException("another server is still changing the tables");
        }
        Access access;
        try {
            access = migrate(connection);
        } catch (SQLException | RuntimeException failure) {
            unlockAfter(failure, connection);
            throw failure;
        }
        dialect.unlock(connection, Lock.MIGRATION);
        return access;
    }

    private void unlockAfter(Exception failure, Connection connection) {
        try {
            dialect.unlock(connection, Lock.MIGRATION);
        } catch (SQLException lost) {
            failure.addSuppressed(lost);
        }
    }

    private Access migrate(Connection connection) throws SQLException {
        execute(connection, VERSION_TABLE);
        int current = highest(connection, "version");
        for (Migration migration : migrations) {
            if (migration.version() > current) {
                apply(connection, migration);
            }
        }
        return access(connection);
    }

    public Access access(Connection connection) throws SQLException {
        int known = migrations.getLast().version();
        return highest(connection, "writable_from") > known ? Access.TOO_OLD : Access.WRITE;
    }

    private void apply(Connection connection, Migration migration) throws SQLException {
        for (String statement : statements(read(migration.file()))) {
            execute(connection, statement);
        }
        try (PreparedStatement note = connection.prepareStatement(
                "INSERT INTO rooklogs_schema_version (version, writable_from, applied_at) VALUES (?, ?, ?)")) {
            note.setInt(1, migration.version());
            note.setInt(2, migration.writableFrom());
            note.setLong(3, System.currentTimeMillis());
            note.executeUpdate();
        }
    }

    private static int highest(Connection connection, String column) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet result =
                        statement.executeQuery("SELECT MAX(" + column + ") FROM rooklogs_schema_version")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    static List<String> statements(String file) {
        String sql = file.lines().filter(line -> !line.strip().startsWith("--")).collect(Collectors.joining("\n"));
        return Arrays.stream(sql.split(";\\s*(\\n|$)"))
                .map(String::strip)
                .filter(statement -> !statement.isEmpty())
                .toList();
    }

    private String read(String file) {
        String path = "/migrations/" + dialect.folder() + "/" + file;
        try (InputStream in = Migrations.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("The jar has no " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException damaged) {
            throw new IllegalStateException("Failed to read " + path + " of the jar", damaged);
        }
    }
}
