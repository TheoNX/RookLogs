package io.github.theonx.rooklogs.database;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.sql.SQLException;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Needs no Docker, but waits for as long as RookLogs does. */
@Tag("docker")
class ConnectionsTest {

    private static final Duration LONGEST = Duration.ofSeconds(25);

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "SQLITE")
    void aServerThatNeverAnswersIsGivenUp(DatabaseType type) throws Exception {
        // the system takes the connection, and nobody reads from it
        try (ServerSocket mute = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            DatabaseConfig config =
                    new DatabaseConfig(type, "127.0.0.1", mute.getLocalPort(), "logs", "rook", "x", false);
            long start = System.nanoTime();
            assertThrows(SQLException.class, () -> new Connections(config, null).open().close());
            assertTrue(System.nanoTime() - start < LONGEST.toNanos());
        }
    }
}
