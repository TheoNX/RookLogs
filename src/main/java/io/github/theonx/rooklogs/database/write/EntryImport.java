package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.database.SqlErrors;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.ImportId;
import io.github.theonx.rooklogs.entry.Punishment;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Stores entries of another plugin on a connection of its own, without those that are there already. */
public final class EntryImport implements AutoCloseable {

    private static final int MAX_TRIES = 5;
    // the other plugin only has full seconds, and flags that were combined have the time of the first one
    private static final long BEFORE = Duration.ofSeconds(7).toMillis();
    private static final long AFTER = Duration.ofSeconds(2).toMillis();

    private final Connection connection;
    private final Dialect dialect;
    private final EntryStore store;

    public EntryImport(Connection connection, Dialect dialect) {
        this.connection = connection;
        this.dialect = dialect;
        this.store = new EntryStore(connection, dialect);
    }

    /** Returns how many were new. */
    public int store(String server, List<Entry> entries) throws SQLException {
        for (int attempt = 1; ; attempt++) {
            try {
                List<Entry> missing = missing(entries);
                store.store(server, missing);
                return missing.size();
            } catch (SQLException failure) {
                if (attempt == MAX_TRIES || !SqlErrors.isConflict(failure)) {
                    throw failure;
                }
            }
        }
    }

    private List<Entry> missing(List<Entry> entries) throws SQLException {
        List<Entry> missing = new ArrayList<>();
        for (Entry entry : entries) {
            if (!isStored(entry)) {
                missing.add(entry);
            }
        }
        return missing;
    }

    private boolean isStored(Entry entry) throws SQLException {
        String sql = switch (entry) {
            case Flag flag -> "SELECT e.id FROM rooklogs_" + flag.side().table() + "_flag e JOIN rooklogs_"
                    + flag.side().table() + "_check c ON c.id = e.check_id"
                    + " WHERE e.player = ? AND e.created_at BETWEEN ? AND ? AND e.kind = ?"
                    + " AND c.check_key = ? AND c.type = ?";
            case Punishment punishment -> "SELECT e.id FROM rooklogs_" + punishment.side().table() + "_punishment e"
                    + " WHERE e.player = ? AND e.created_at BETWEEN ? AND ? AND e.kind = ?";
        };
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            Parameters parameters = new Parameters(statement, dialect)
                    .add(entry.player())
                    .add(entry.createdAt() - BEFORE)
                    .add(entry.createdAt() + AFTER);
            switch (entry) {
                case Flag flag -> add(parameters.add(flag.kind().stored()), flag.check());
                case Punishment punishment -> parameters.add(punishment.kind().stored());
            }
            return hasItOrTheOriginal(statement, entry.id());
        }
    }

    private static void add(Parameters parameters, Check check) throws SQLException {
        parameters.add(check.key()).add(check.type());
    }

    private boolean hasItOrTheOriginal(PreparedStatement statement, UUID id) throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                UUID stored = dialect.uuid(result, "id");
                if (stored.equals(id) || !ImportId.isOne(stored)) {
                    return true;
                }
            }
            return false;
        }
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
