package io.github.theonx.rooklogs.discord.post;

/** Where the file of a recording is, as far as a post tells. */
public enum RecordingState {
    /** It is on its way into the post, or the anticheat keeps it without posting it. */
    KEPT,
    ATTACHED,
    TOO_LARGE,
    /** The anticheat posts the file itself and deletes it then. */
    POSTED_BY_ROOK,
    /** The same, but it may have been too large, and is then still here. */
    MAYBE_POSTED_BY_ROOK
}
