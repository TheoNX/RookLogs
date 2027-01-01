package io.github.theonx.rooklogs.discord.send;

import java.io.IOException;

/** Discord may have taken a new post, but did not say so. */
final class UnsurePostException extends IOException {

    private static final long serialVersionUID = 1;

    UnsurePostException(String problem) {
        super(problem);
    }
}
