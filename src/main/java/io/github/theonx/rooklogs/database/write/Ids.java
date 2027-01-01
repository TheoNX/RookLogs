package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class Ids {

    private record CheckKey(Side side, String key, String type) {}

    private record Named(int id, String name) {}

    private final Connection connection;
    private final Dialect dialect;
    private final Map<String, Integer> servers = new HashMap<>();
    private final Map<CheckKey, Integer> checks = new HashMap<>();

    Ids(Connection connection, Dialect dialect) {
        this.connection = connection;
        this.dialect = dialect;
    }

    int server(String name) throws SQLException {
        Integer known = servers.get(name);
        if (known == null) {
            known = findOrInsert(
                    "SELECT id, name FROM rooklogs_server WHERE name = ?",
                    "INSERT INTO rooklogs_server (name) VALUES (?) " + dialect.skipExisting(),
                    List.of(name),
                    List.of(name)).id();
            servers.put(name, known);
        }
        return known;
    }

    int check(Side side, Check check) throws SQLException {
        CheckKey key = new CheckKey(side, check.key(), check.type());
        Integer known = checks.get(key);
        if (known == null) {
            known = findOrInsertCheck("rooklogs_" + side.table() + "_check", check);
            checks.put(key, known);
        }
        return known;
    }

    private int findOrInsertCheck(String table, Check check) throws SQLException {
        Named found = findOrInsert(
                "SELECT id, name FROM " + table + " WHERE check_key = ? AND type = ?",
                "INSERT INTO " + table + " (check_key, type, name) VALUES (?, ?, ?) " + dialect.skipExisting(),
                List.of(check.key(), check.type()),
                List.of(check.key(), check.type(), check.name()));
        if (!found.name().equals(check.name())) {
            update(
                    "UPDATE " + table + " SET name = ? WHERE check_key = ? AND type = ?",
                    List.of(check.name(), check.key(), check.type()));
        }
        return found.id();
    }

    // another server may insert the same one in between, so its id is always read back
    private Named findOrInsert(String select, String insert, List<String> key, List<String> row) throws SQLException {
        Optional<Named> found = find(select, key);
        if (found.isPresent()) {
            return found.get();
        }
        update(insert, row);
        return find(select, key).orElseThrow(() -> new SQLException("the database did not store " + row));
    }

    private Optional<Named> find(String select, List<String> key) throws SQLException {
        try (PreparedStatement statement = prepare(select, key);
                ResultSet result = statement.executeQuery()) {
            return result.next() ? Optional.of(new Named(result.getInt(1), result.getString(2))) : Optional.empty();
        }
    }

    private void update(String sql, List<String> values) throws SQLException {
        try (PreparedStatement statement = prepare(sql, values)) {
            statement.executeUpdate();
        }
    }

    private PreparedStatement prepare(String sql, List<String> values) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        Parameters parameters = new Parameters(statement, dialect);
        for (String value : values) {
            parameters.add(value);
        }
        return statement;
    }
}
