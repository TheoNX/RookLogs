package io.github.theonx.rooklogs.rook;

import ac.rook.api.alert.event.RookCheckAlertEvent;
import ac.rook.api.recording.event.RookRecordingSaveEvent;
import ac.rook.api.recording.store.RookStoredRecording;
import io.github.theonx.rooklogs.discord.post.Alert;
import io.github.theonx.rooklogs.discord.post.Recording;
import io.github.theonx.rooklogs.entry.Side;
import java.util.Locale;

/** Turns Rook's events into what is posted. */
final class RookPostEntries {

    private RookPostEntries() {}

    static Alert alert(RookCheckAlertEvent event, long now) {
        return new Alert(
                Side.ROOK,
                event.user().uuid(),
                event.user().name(),
                RookEntries.client(event.user()),
                event.name(),
                event.count(),
                (double) event.violations(),
                event.details(),
                now);
    }

    static Recording recording(RookRecordingSaveEvent event) {
        RookStoredRecording recording = event.recording();
        return new Recording(
                recording.id(),
                recording.playerId(),
                recording.playerName(),
                recording.start().toEpochMilli(),
                recording.length().orElse(null),
                reason(event),
                recording.flags(),
                event.file(),
                event.file().toFile().length());
    }

    private static String reason(RookRecordingSaveEvent event) {
        String reason = event.label().map(Enum::name).orElse(event.reason().name()).toLowerCase(Locale.ROOT);
        return event.recording().savedFor().map(why -> reason + ", " + why).orElse(reason);
    }
}
