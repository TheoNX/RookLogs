package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.database.Dialect;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.jspecify.annotations.Nullable;

record Row(ResultSet result, Dialect dialect) {

    StoredEntry flag(Side side, StoredPlayer player) throws SQLException {
        Flag flag = new Flag(
                side,
                dialect.uuid(result, "id"),
                player.uuid(),
                player.name(),
                result.getLong("created_at"),
                check(),
                Flag.Kind.of(text("kind")),
                decimal("level"),
                result.getInt("count"),
                result.getBoolean("alerted"),
                text("reason"),
                text("details"),
                client());
        return new StoredEntry(flag, text("server_name"));
    }

    StoredEntry punishment(Side side, StoredPlayer player) throws SQLException {
        Punishment punishment = new Punishment(
                side,
                dialect.uuid(result, "id"),
                player.uuid(),
                player.name(),
                result.getLong("created_at"),
                Punishment.Kind.of(text("kind")),
                result.getString("check_key") == null ? null : check(),
                decimal("level"),
                text("reason"),
                text("details"),
                text("command"),
                text("source"),
                text("issued_by"),
                number("duration"),
                client());
        return new StoredEntry(punishment, text("server_name"));
    }

    Check check() throws SQLException {
        return new Check(text("check_key"), text("check_type"), text("check_name"));
    }

    private Client client() throws SQLException {
        Long ping = number("ping");
        return new Client(text("client_version"), text("client_brand"), ping == null ? null : ping.intValue());
    }

    private String text(String column) throws SQLException {
        String text = result.getString(column);
        return text == null ? "" : text;
    }

    private @Nullable Long number(String column) throws SQLException {
        long number = result.getLong(column);
        return result.wasNull() ? null : (Long) number;
    }

    private @Nullable Double decimal(String column) throws SQLException {
        double decimal = result.getDouble(column);
        return result.wasNull() ? null : (Double) decimal;
    }
}
