package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.database.Dialect;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

final class Conditions {

    private final List<String> conditions = new ArrayList<>();
    private final List<Object> values = new ArrayList<>();

    Conditions add(String condition, Object... parameters) {
        conditions.add(condition);
        values.addAll(List.of(parameters));
        return this;
    }

    Conditions addAnyOf(String column, Collection<?> allowed) {
        return allowed.isEmpty() ? add("1 = 0") : add(column + " IN " + marks(allowed), allowed.toArray());
    }

    Conditions addNoneOf(String column, Collection<?> hidden) {
        return hidden.isEmpty() ? this : add(column + " NOT IN " + marks(hidden), hidden.toArray());
    }

    private static String marks(Collection<?> values) {
        return "(" + String.join(", ", Collections.nCopies(values.size(), "?")) + ")";
    }

    String sql() {
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    void bind(PreparedStatement statement, Dialect dialect) throws SQLException {
        for (int index = 0; index < values.size(); index++) {
            if (values.get(index) instanceof UUID uuid) {
                dialect.setUuid(statement, index + 1, uuid);
            } else {
                statement.setObject(index + 1, values.get(index));
            }
        }
    }
}
