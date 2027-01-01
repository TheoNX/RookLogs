package io.github.theonx.rooklogs.rook;

import ac.rook.api.RookApi;
import ac.rook.api.recording.RookRecordingStatus;
import ac.rook.api.recording.RookRecordings;
import ac.rook.api.user.RookUser;
import ac.rook.api.user.RookUsers;
import java.util.UUID;

/** Knows who is in a recording of Rook just now. */
final class RecordedPlayers {

    private final RookUsers users;
    private final RookRecordings recordings;

    RecordedPlayers(RookApi rook) {
        this.users = rook.users();
        this.recordings = rook.recordings();
    }

    boolean contains(UUID player) {
        return users.byUuid(player).filter(this::contains).isPresent();
    }

    boolean contains(RookUser user) {
        RookRecordingStatus status = recordings.status(user);
        return status == RookRecordingStatus.AUTOMATIC || status == RookRecordingStatus.REQUESTED;
    }
}
