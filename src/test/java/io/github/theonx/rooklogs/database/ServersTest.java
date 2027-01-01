package io.github.theonx.rooklogs.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.database.Migrations.Access;
import io.github.theonx.rooklogs.database.read.TimeLimitCheck;
import io.github.theonx.rooklogs.database.write.StoreChecks;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("docker")
@Execution(ExecutionMode.CONCURRENT)
class ServersTest {

    private static final int SERVERS = 4;

    @ParameterizedTest(name = "{1}")
    @CsvSource({
        "MARIADB, mariadb:10.6",
        "MARIADB, mariadb:11.8",
        "MARIADB, mariadb:latest",
        "MYSQL, mysql:8.0",
        "MYSQL, mysql:8.4",
        "POSTGRESQL, postgres:15-alpine",
        "POSTGRESQL, postgres:18-alpine"
    })
    void aDatabaseOfSeveralServers(DatabaseType type, String image) throws Exception {
        try (Server server = Server.start(type, image)) {
            severalAtOnce(server.connections());
            Tables.runTwice(server.connections());
            Tables.upperAndLowerCaseDiffer(server.connections());
            Tables.aNewerVersion(server.connections());
            newTables(server);
            StoreChecks.run(server.connections(), type);
            newTables(server);
            encrypted(server.config());
            oneLineForAWrongLogin(server.config());
            Outages.aCrashLosesNothing(server);
            TimeLimitCheck.run(server.connections());
            oneLineForAMissingRight(server);
        }
    }

    private static void severalAtOnce(Connections connections) throws Exception {
        CyclicBarrier together = new CyclicBarrier(SERVERS);
        Callable<Access> server = () -> {
            try (Connection connection = connections.open()) {
                together.await();
                return new Migrations(connections.dialect()).run(connection);
            }
        };
        try (ExecutorService threads = Executors.newFixedThreadPool(SERVERS)) {
            List<Future<Access>> started = new ArrayList<>();
            for (int i = 0; i < SERVERS; i++) {
                started.add(threads.submit(server));
            }
            for (Future<Access> each : started) {
                assertEquals(Access.WRITE, each.get());
            }
        }
        try (Connection connection = connections.open()) {
            Tables.allThere(connection);
        }
    }

    // MariaDB before 11.4 and the image of PostgreSQL have no certificate, so there it has to be refused
    private static void encrypted(DatabaseConfig config) {
        DatabaseConfig tls = new DatabaseConfig(
                config.type(), config.host(), config.port(), config.database(), config.username(), config.password(),
                true);
        try (Connection connection = new Connections(tls, null).open()) {
            assertTrue(isEncrypted(connection, config.type()));
        } catch (SQLException refused) {
            assertTrue(config.type() != DatabaseType.MYSQL, () -> "MySQL has a certificate: " + refused);
            String text = Failure.reason(tls, refused);
            assertTrue(text.contains("TLS") || text.contains("SSL"), text);
        }
    }

    private static boolean isEncrypted(Connection connection, DatabaseType type) throws SQLException {
        if (type == DatabaseType.POSTGRESQL) {
            return Tables.number(
                            connection, "SELECT CASE WHEN ssl THEN 1 ELSE 0 END FROM pg_stat_ssl"
                                    + " WHERE pid = pg_backend_pid()")
                    == 1;
        }
        try (var statement = connection.createStatement();
                var result = statement.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")) {
            return result.next() && !result.getString(2).isEmpty();
        }
    }

    private static void newTables(Server server) throws SQLException {
        try (Connection connection = server.connections().open()) {
            Tables.dropAll(connection);
            new Migrations(server.connections().dialect()).run(connection);
        }
    }

    private static void oneLineForAWrongLogin(DatabaseConfig right) throws Exception {
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            var password = threads.submit(() -> Outages.onlyLine(changed(right, right.port(), "logs", "wrong!")));
            var database = threads.submit(() -> Outages.onlyLine(
                    changed(right, right.port(), "missing", Server.PASSWORD)));
            var port = threads.submit(() -> Outages.onlyLine(changed(right, 1, "logs", Server.PASSWORD)));
            assertTrue(password.get().contains("the login of \"rook\" was refused"), password.get());
            assertTrue(database.get().contains("\"missing\""), database.get());
            assertTrue(port.get().contains("not reachable"), port.get());
        }
    }

    private static DatabaseConfig changed(DatabaseConfig right, int port, String database, String password) {
        return new DatabaseConfig(right.type(), right.host(), port, database, right.username(), password, false);
    }

    // the driver of MariaDB words the same error differently at each try
    private static void oneLineForAMissingRight(Server server) throws Exception {
        if (server.config().type() == DatabaseType.POSTGRESQL) {
            return;
        }
        try (Connection connection = server.connections().open()) {
            Tables.execute(connection, "DROP TABLE rooklogs_webhook_limit");
            Tables.execute(connection, "DELETE FROM rooklogs_schema_version");
        }
        server.asRoot("REVOKE CREATE ON logs.* FROM 'rook'@'%'");
        String line = Outages.onlyLine(server.config());
        assertTrue(line.contains("denied"), line);
    }
}
