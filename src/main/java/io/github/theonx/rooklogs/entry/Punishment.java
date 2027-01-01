package io.github.theonx.rooklogs.entry;

import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Punishment(
        Side side,
        UUID id,
        UUID player,
        String playerName,
        long createdAt,
        Kind kind,
        @Nullable Check check,
        @Nullable Double level,
        String reason,
        String details,
        String command,
        String source,
        String issuedBy,
        @Nullable Long durationMillis,
        Client client)
        implements Entry {

    public enum Kind {
        BAN,
        KICK,
        WARNING,
        MUTE,
        DISCONNECT,
        OTHER;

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
            return OTHER;
        }
    }

    public Punishment {
        playerName = Text.clean(playerName, 32);
        level = level != null && Double.isFinite(level) ? level : null;
        reason = Text.clean(reason, 1024);
        details = Text.clean(details, 1024);
        command = Text.clean(command, 1024);
        source = Text.clean(source, 64);
        issuedBy = Text.clean(issuedBy, 64);
    }

    /** False for one by another plugin, and for the end of a broken connection. */
    public boolean isOfOwnCheck() {
        return check != null && check.type().equals(Check.OWN);
    }
}
