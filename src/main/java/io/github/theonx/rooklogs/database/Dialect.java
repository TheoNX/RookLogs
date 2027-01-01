package io.github.theonx.rooklogs.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

public enum Dialect {
    SQLITE("sqlite", "ON CONFLICT DO NOTHING", Dialect.NEWER_NAME) {
        @Override
        public boolean lock(Connection connection, Lock lock) {
            return true;
        }

        @Override
        public void unlock(Connection connection, Lock lock) {}
    },

    MYSQL("mysql", "ON DUPLICATE KEY UPDATE id = id", Dialect.MYSQL_NEWER_NAME) {
        @Override
        public boolean lock(Connection connection, Lock lock) throws SQLException {
            return isTrue(connection, "SELECT GET_LOCK(" + name(lock) + ", " + lock.waitSeconds() + ")");
        }

        @Override
        public void unlock(Connection connection, Lock lock) throws SQLException {
            isTrue(connection, "SELECT RELEASE_LOCK(" + name(lock) + ")");
        }

        // MariaDB reads the whole table for a player who has a large part of it
        @Override
        public String byPrimaryKey() {
            return " FORCE INDEX (PRIMARY)";
        }

        // the lock is of the whole server, not of the database, and has at most 64 characters
        private String name(Lock lock) {
            return "CONCAT('rooklogs:" + lock.ordinal() + ":', MD5(DATABASE()))";
        }
    },

    POSTGRESQL("postgresql", "ON CONFLICT DO NOTHING", Dialect.NEWER_NAME) {
        private static final int ROOKLOGS = 0x726f6f6b;

        @Override
        public boolean lock(Connection connection, Lock lock) throws SQLException {
            long end = System.nanoTime() + lock.waitSeconds() * 1_000_000_000L;
            while (!isTrue(connection, "SELECT pg_try_advisory_lock(" + key(lock) + ")")) {
                if (System.nanoTime() >= end) {
                    return false;
                }
                pause(connection);
            }
            return true;
        }

        @Override
        public void unlock(Connection connection, Lock lock) throws SQLException {
            isTrue(connection, "SELECT pg_advisory_unlock(" + key(lock) + ")");
        }

        @Override
        public void setUuid(PreparedStatement statement, int index, UUID uuid) throws SQLException {
            statement.setObject(index, uuid);
        }

        @Override
        public UUID uuid(ResultSet result, String column) throws SQLException {
            return result.getObject(column, UUID.class);
        }

        private String key(Lock lock) {
            return ROOKLOGS + ", " + lock.ordinal();
        }

        private void pause(Connection connection) throws SQLException {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SELECT pg_sleep(0.1)");
            }
        }
    };

    public enum Lock {
        MIGRATION(30),
        CLEANING(0);

        private final int waitSeconds;

        Lock(int waitSeconds) {
            this.waitSeconds = waitSeconds;
        }

        int waitSeconds() {
            return waitSeconds;
        }
    }

    private static final String NEWER_NAME = """
            ON CONFLICT (uuid) DO UPDATE SET
                name = excluded.name, name_lower = excluded.name_lower, last_seen = excluded.last_seen
            WHERE excluded.last_seen > rooklogs_player.last_seen""";

    // MySQL assigns from left to right, so last_seen has to be the last one
    private static final String MYSQL_NEWER_NAME = """
            ON DUPLICATE KEY UPDATE
                name = IF(VALUES(last_seen) > last_seen, VALUES(name), name),
                name_lower = IF(VALUES(last_seen) > last_seen, VALUES(name_lower), name_lower),
                last_seen = GREATEST(last_seen, VALUES(last_seen))""";

    private final String folder;
    private final String skipExisting;
    private final String updatePlayer;

    Dialect(String folder, String skipExisting, String updatePlayer) {
        this.folder = folder;
        this.skipExisting = skipExisting;
        this.updatePlayer = updatePlayer;
    }

    String folder() {
        return folder;
    }

    /** Follows a table that is searched by the start of its primary key. */
    public String byPrimaryKey() {
        return "";
    }

    public String skipExisting() {
        return skipExisting;
    }

    public String updatePlayer() {
        return updatePlayer;
    }

    public abstract boolean lock(Connection connection, Lock lock) throws SQLException;

    public abstract void unlock(Connection connection, Lock lock) throws SQLException;

    public void setUuid(PreparedStatement statement, int index, UUID uuid) throws SQLException {
        statement.setBytes(index, UuidBytes.of(uuid));
    }

    public UUID uuid(ResultSet result, String column) throws SQLException {
        return UuidBytes.read(result.getBytes(column));
    }

    private static boolean isTrue(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            return result.next() && result.getBoolean(1);
        }
    }
}
