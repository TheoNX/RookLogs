package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.ImportId;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reads the tables of PolarLogs, each of which has the entries of one or several servers. */
final class PolarLogsRows {

    /** {@code read}: with those that are no entry. */
    record Step(List<Entry> entries, int read, long lastId) {}

    private static final String PREFIX = "polar_logs_";
    private static final Pattern NAME = Pattern.compile("(?i)" + PREFIX + "\\w+");
    private static final int ROWS = 500;

    private final Connection connection;

    PolarLogsRows(Connection connection) {
        this.connection = connection;
    }

    List<String> tables() throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT table_name FROM information_schema.tables"
                        + " WHERE table_schema = DATABASE() ORDER BY table_name")) {
            while (result.next()) {
                String name = result.getString(1);
                if (NAME.matcher(name).matches()) {
                    tables.add(name);
                }
            }
        }
        return tables;
    }

    static String server(String table) {
        return table.substring(PREFIX.length());
    }

    long count(String table) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM `" + table + "`")) {
            result.next();
            return result.getLong(1);
        }
    }

    Step after(long id, String table) throws SQLException {
        String sql = "SELECT id, type, player_name, player_uuid, player_version, player_latency, player_brand, vl,"
                + " check_type, check_name, details, punishment_type, punishment_reason,"
                + " UNIX_TIMESTAMP(timestamp) AS seconds FROM `" + table + "` WHERE id > ? ORDER BY id LIMIT " + ROWS;
        List<Entry> entries = new ArrayList<>();
        int read = 0;
        long last = id;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet row = statement.executeQuery()) {
                while (row.next()) {
                    read++;
                    last = row.getLong("id");
                    entry(row, ImportId.of(table + "/" + last)).ifPresent(entries::add);
                }
            }
        }
        return new Step(entries, read, last);
    }

    private static Optional<Entry> entry(ResultSet row, UUID id) throws SQLException {
        Optional<UUID> player = uuid(text(row, "player_uuid"));
        if (player.isEmpty()) {
            return Optional.empty();
        }
        return switch (text(row, "type")) {
            case "detection" -> Optional.of(flag(row, id, player.get(), Flag.Kind.DETECTION));
            case "mitigation" -> Optional.of(flag(row, id, player.get(), Flag.Kind.MITIGATION));
            case "cloud_detection" -> Optional.of(flag(row, id, player.get(), Flag.Kind.CLOUD));
            case "punishment" -> Optional.of(punishment(row, id, player.get()));
            default -> Optional.empty();
        };
    }

    private static Flag flag(ResultSet row, UUID id, UUID player, Flag.Kind kind) throws SQLException {
        String type = text(row, "check_type");
        return new Flag(
                Side.POLAR,
                id,
                player,
                text(row, "player_name"),
                time(row),
                kind == Flag.Kind.CLOUD
                        ? PolarChecks.cloud(List.of(type))
                        : PolarChecks.local(type, text(row, "check_name")),
                kind,
                kind == Flag.Kind.CLOUD ? null : row.getObject("vl", Double.class),
                1,
                kind != Flag.Kind.MITIGATION,
                "",
                PolarText.details(row.getString("details")),
                new Client(
                        text(row, "player_version"),
                        text(row, "player_brand"),
                        row.getObject("player_latency", Integer.class)));
    }

    private static Punishment punishment(ResultSet row, UUID id, UUID player) throws SQLException {
        return new Punishment(
                Side.POLAR,
                id,
                player,
                text(row, "player_name"),
                time(row),
                Punishment.Kind.of(text(row, "punishment_type").toLowerCase(Locale.ROOT)),
                null,
                null,
                PolarText.plain(row.getString("punishment_reason")),
                "",
                "",
                "",
                "",
                null,
                Client.UNKNOWN);
    }

    private static long time(ResultSet row) throws SQLException {
        return Math.round(row.getDouble("seconds") * 1_000);
    }

    private static Optional<UUID> uuid(String text) {
        try {
            return Optional.of(UUID.fromString(text));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    private static String text(ResultSet row, String column) throws SQLException {
        @Nullable String text = row.getString(column);
        return text == null ? "" : text;
    }
}
