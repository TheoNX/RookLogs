package io.github.theonx.rooklogs.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** How large a file each webhook takes, as far as a refused one has shown it. */
public final class WebhookLimits {

    public record Limit(long bytes, long learnedAt) {}

    private final Connections connections;

    public WebhookLimits(Connections connections) {
        this.connections = connections;
    }

    public Optional<Limit> find(long webhookId) throws SQLException {
        String sql = "SELECT bytes, learned_at FROM rooklogs_webhook_limit WHERE webhook_id = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, webhookId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(new Limit(result.getLong(1), result.getLong(2))) : Optional.empty();
            }
        }
    }

    public void save(long webhookId, Limit limit) throws SQLException {
        String sql = "INSERT INTO rooklogs_webhook_limit (webhook_id, bytes, learned_at) VALUES (?, ?, ?)";
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            delete(connection, webhookId);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, webhookId);
                statement.setLong(2, limit.bytes());
                statement.setLong(3, limit.learnedAt());
                statement.executeUpdate();
            }
            connection.commit();
        }
    }

    private static void delete(Connection connection, long webhookId) throws SQLException {
        try (PreparedStatement statement =
                connection.prepareStatement("DELETE FROM rooklogs_webhook_limit WHERE webhook_id = ?")) {
            statement.setLong(1, webhookId);
            statement.executeUpdate();
        }
    }
}
