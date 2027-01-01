package io.github.theonx.rooklogs.entry;

import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Flag(
        Side side,
        UUID id,
        UUID player,
        String playerName,
        long createdAt,
        Check check,
        Kind kind,
        @Nullable Double level,
        int count,
        boolean alerted,
        String reason,
        String details,
        Client client)
        implements Entry {

    public enum Kind {
        FLAG,
        DETECTION,
        MITIGATION,
        CLOUD;

        public String stored() {
            return name().toLowerCase(Locale.ROOT);
        }

        // a newer RookLogs on another server may have stored a kind that this one does not know
        public static Kind of(String stored) {
            for (Kind kind : values()) {
                if (kind.stored().equals(stored)) {
                    return kind;
                }
            }
            return FLAG;
        }
    }

    public Flag {
        playerName = Text.clean(playerName, 32);
        level = level != null && Double.isFinite(level) ? level : null;
        reason = Text.clean(reason, 255);
        details = Text.clean(details, 1024);
    }

    public Flag and(Flag later) {
        return new Flag(
                side, id, player, playerName, createdAt, check, kind, later.level, count + later.count,
                alerted || later.alerted, reason, later.details, later.client);
    }
}
