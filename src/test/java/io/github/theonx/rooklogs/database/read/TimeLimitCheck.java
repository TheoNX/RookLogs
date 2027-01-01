package io.github.theonx.rooklogs.database.read;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.database.Connections;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;

public final class TimeLimitCheck {

    private static final String ENDLESS = "SELECT COUNT(*) FROM rooklogs_rook_flag a, rooklogs_rook_flag b,"
            + " rooklogs_rook_flag c, rooklogs_rook_flag d, rooklogs_rook_flag e, rooklogs_rook_flag f,"
            + " rooklogs_rook_flag g, rooklogs_rook_flag h"
            + " WHERE a.ping + b.ping + c.ping + d.ping + e.ping + f.ping + g.ping + h.ping < 0";

    private TimeLimitCheck() {}

    public static void run(Connections connections) throws SQLException {
        long start = System.nanoTime();
        try (TimeLimit limit = new TimeLimit(Duration.ofMillis(500));
                Connection connection = connections.open();
                Statement statement = connection.createStatement()) {
            assertThrows(SQLException.class, () -> limit.run(statement, () -> {
                try (ResultSet result = statement.executeQuery(ENDLESS)) {
                    return result.next();
                }
            }));
        }
        assertTrue(System.nanoTime() - start < Duration.ofSeconds(5).toNanos());
    }
}
