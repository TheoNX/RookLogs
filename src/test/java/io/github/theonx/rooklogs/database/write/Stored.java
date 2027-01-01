package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.database.Connections;
import io.github.theonx.rooklogs.database.Migrations;
import io.github.theonx.rooklogs.entry.Entry;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class Stored {

    private Stored() {}

    public static void store(Connections connections, List<Entry> entries) throws SQLException {
        try (Connection connection = connections.open()) {
            new Migrations(connections.dialect()).run(connection);
            new EntryStore(connection, connections.dialect()).store("Lobby", entries);
        }
    }
}
