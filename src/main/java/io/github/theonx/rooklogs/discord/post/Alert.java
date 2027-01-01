package io.github.theonx.rooklogs.discord.post;

import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Side;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Tells staff about one check. {@code level} and {@code details} are of its last flag. */
public record Alert(
        Side side,
        UUID player,
        String playerName,
        Client client,
        String check,
        int count,
        @Nullable Double level,
        String details,
        long time) {

    Alert and(Alert later) {
        return new Alert(
                side,
                player,
                later.playerName,
                later.client,
                check,
                count + later.count,
                later.level,
                later.details,
                later.time);
    }
}
