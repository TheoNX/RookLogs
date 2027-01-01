package io.github.theonx.rooklogs.database;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.theonx.rooklogs.database.Migrations.Access;
import io.github.theonx.rooklogs.database.Migrations.Migration;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class Tables {

    private static final Set<String> NAMES = Set.of(
            "rooklogs_player", "rooklogs_server", "rooklogs_rook_check", "rooklogs_polar_check", "rooklogs_rook_flag",
            "rooklogs_polar_flag", "rooklogs_rook_punishment", "rooklogs_polar_punishment", "rooklogs_webhook_limit",
            "rooklogs_schema_version");

    private Tables() {}

    public static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    public static int number(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getInt(1);
        }
    }

    static void dropAll(Connection connection) throws SQLException {
        for (String name : NAMES) {
            execute(connection, "DROP TABLE " + name);
        }
    }

    static void allThere(Connection connection) throws SQLException {
        Set<String> found = new TreeSet<>();
        try (ResultSet tables = connection.getMetaData()
                .getTables(connection.getCatalog(), null, "rooklogs%", new String[] {"TABLE"})) {
            while (tables.next()) {
                found.add(tables.getString("TABLE_NAME"));
            }
        }
        assertEquals(new TreeSet<>(NAMES), found);
        assertEquals(1, number(connection, "SELECT COUNT(*) FROM rooklogs_schema_version"));
    }

    static void runTwice(Connections connections) throws SQLException {
        Migrations migrations = new Migrations(connections.dialect());
        try (Connection connection = connections.open()) {
            assertEquals(Access.WRITE, migrations.run(connection));
            allThere(connection);
            assertEquals(Access.WRITE, migrations.run(connection));
            allThere(connection);
            execute(connection, "DELETE FROM rooklogs_schema_version");
            assertEquals(Access.WRITE, migrations.run(connection));
            allThere(connection);
        }
    }

    static void upperAndLowerCaseDiffer(Connections connections) throws SQLException {
        try (Connection connection = connections.open()) {
            execute(connection, "INSERT INTO rooklogs_server (name) VALUES ('Lobby')");
            execute(connection, "INSERT INTO rooklogs_server (name) VALUES ('lobby')");
            assertEquals(1, number(connection, "SELECT COUNT(*) FROM rooklogs_server WHERE name = 'lobby'"));
            execute(connection, "DELETE FROM rooklogs_server");
        }
    }

    static void aNewerVersion(Connections connections) throws SQLException {
        Migrations old = new Migrations(connections.dialect());
        Migration first = Migrations.ALL.getFirst();
        try (Connection connection = connections.open()) {
            new Migrations(connections.dialect(), List.of(first, new Migration(2, first.file(), 1))).run(connection);
            assertEquals(Access.WRITE, old.run(connection));
            new Migrations(
                            connections.dialect(),
                            List.of(first, new Migration(2, first.file(), 1), new Migration(3, first.file(), 3)))
                    .run(connection);
            assertEquals(Access.TOO_OLD, old.run(connection));
            assertEquals(3, number(connection, "SELECT MAX(version) FROM rooklogs_schema_version"));
        }
    }
}
