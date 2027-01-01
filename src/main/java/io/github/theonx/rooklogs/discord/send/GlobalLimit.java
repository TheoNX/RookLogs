package io.github.theonx.rooklogs.discord.send;

import java.time.Duration;

/** Discord's limit for everything this server sends, whichever webhook it goes to. */
final class GlobalLimit {

    private volatile long endsAt = System.nanoTime();

    void waitFor(Duration duration) {
        endsAt = System.nanoTime() + duration.toNanos();
    }

    long nanosLeft() {
        return endsAt - System.nanoTime();
    }
}
