package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.discord.post.PunishmentPost;
import io.github.theonx.rooklogs.discord.post.Recording;
import io.github.theonx.rooklogs.discord.send.Message;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.UUID;

/** The posted punishments whose recording is not there yet, the oldest first. */
final class SentPunishments {

    private static final int MAX = 1_000;
    // a recording's length is not exact to the millisecond
    private static final long MARGIN = Duration.ofSeconds(2).toMillis();

    record Sent(PunishmentPost post, Message message, WebhookAddress webhook) {

        private boolean isOf(UUID player) {
            return post.punishment().player().equals(player);
        }

        private long time() {
            return post.punishment().createdAt();
        }
    }

    private final Deque<Sent> waiting = new ArrayDeque<>();

    synchronized void add(Sent sent) {
        waiting.addLast(sent);
        if (waiting.size() > MAX) {
            waiting.removeFirst();
        }
    }

    /** The last one in the recording. A player who joined again may have a later one, which waits for its own. */
    synchronized Optional<Sent> take(Recording recording) {
        long end = recording.length() == null
                ? Long.MAX_VALUE
                : recording.start() + recording.length().toMillis() + MARGIN;
        Optional<Sent> last = waiting.stream()
                .filter(sent -> sent.isOf(recording.player()))
                .filter(sent -> sent.time() >= recording.start() && sent.time() <= end)
                .reduce((_, later) -> later);
        waiting.removeIf(sent -> sent.isOf(recording.player()) && sent.time() <= end);
        return last;
    }
}
