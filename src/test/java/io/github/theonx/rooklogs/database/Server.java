package io.github.theonx.rooklogs.database;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class Server implements AutoCloseable {

    static final String PASSWORD = "p&ss=w/rd %?#";
    private static final Duration START = Duration.ofSeconds(90);

    private final String container;
    private final DatabaseConfig config;

    private Server(String container, DatabaseConfig config) {
        this.container = container;
        this.config = config;
    }

    public static Server start(DatabaseType type, String image) throws IOException, InterruptedException {
        int port = freePort();
        boolean postgres = type == DatabaseType.POSTGRESQL;
        String prefix = type == DatabaseType.MARIADB ? "MARIADB" : "MYSQL";
        List<String> command = new ArrayList<>(List.of("run", "-d", "-p", "127.0.0.1:" + port + ":" + type.port()));
        if (postgres) {
            command.addAll(List.of("-e", "POSTGRES_USER=rook", "-e", "POSTGRES_DB=logs"));
            command.addAll(List.of("-e", "POSTGRES_PASSWORD=" + PASSWORD));
        } else {
            command.addAll(List.of("-e", prefix + "_ROOT_PASSWORD=root"));
            command.addAll(List.of("-e", prefix + "_USER=rook", "-e", prefix + "_DATABASE=logs"));
            command.addAll(List.of("-e", prefix + "_PASSWORD=" + PASSWORD));
        }
        command.add(image);
        String container = docker(command);
        try {
            Server server = new Server(
                    container, new DatabaseConfig(type, "127.0.0.1", port, "logs", "rook", PASSWORD, false));
            server.await();
            return server;
        } catch (IOException | InterruptedException | RuntimeException failure) {
            docker(List.of("rm", "-f", "-v", container));
            throw failure;
        }
    }

    // a fixed port, since Docker picks a new one at a restart
    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    void crashFor(Duration duration) throws IOException, InterruptedException {
        docker(List.of("kill", container));
        Thread.sleep(duration);
        docker(List.of("start", container));
    }

    public DatabaseConfig config() {
        return config;
    }

    public Connections connections() {
        return new Connections(config, null);
    }

    void asRoot(String sql) throws IOException, InterruptedException {
        String client = config.type() == DatabaseType.MARIADB ? "mariadb" : "mysql";
        docker(List.of("exec", container, client, "-uroot", "-proot", "-e", sql + "; FLUSH PRIVILEGES"));
    }

    // the images start once to set themselves up and then again
    private void await() throws IOException, InterruptedException {
        Instant end = Instant.now().plus(START);
        SQLException last = null;
        for (int answers = 0; answers < 3; Thread.sleep(500)) {
            try (Connection connection = connections().open()) {
                answers = connection.isValid(5) ? answers + 1 : 0;
            } catch (SQLException starting) {
                answers = 0;
                last = starting;
            }
            if (Instant.now().isAfter(end)) {
                throw new IOException("The database did not start", last);
            }
        }
    }

    private static String docker(List<String> arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("docker"));
        command.addAll(arguments);
        // what it says while it downloads an image goes to the other stream
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        if (process.waitFor() != 0) {
            throw new IOException("docker " + arguments.getFirst() + " failed: " + output);
        }
        return output.lines().findFirst().orElse("");
    }

    @Override
    public void close() throws IOException {
        try {
            docker(List.of("rm", "-f", "-v", container));
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
        }
    }
}
