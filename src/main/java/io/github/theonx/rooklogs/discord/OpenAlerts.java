package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.discord.post.Alert;
import io.github.theonx.rooklogs.discord.post.AlertPost;
import io.github.theonx.rooklogs.entry.Side;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Holds the alerts of a player by one anticheat for a moment, so that they are one post. */
final class OpenAlerts {

    private record Key(Side side, UUID player) {}

    private final Map<Key, AlertPost> open = new HashMap<>();
    private final ScheduledExecutorService timer;
    private final Duration time;
    private final Consumer<AlertPost> finished;

    OpenAlerts(ScheduledExecutorService timer, Duration time, Consumer<AlertPost> finished) {
        this.timer = timer;
        this.time = time;
        this.finished = finished;
    }

    synchronized void add(Alert alert) {
        Key key = new Key(alert.side(), alert.player());
        AlertPost post = open.get(key);
        if (post != null) {
            post.add(alert);
            return;
        }
        open.put(key, new AlertPost(alert));
        timer.schedule(() -> finish(key), time.toMillis(), TimeUnit.MILLISECONDS);
    }

    void finishAll() {
        List<Key> keys;
        synchronized (this) {
            keys = List.copyOf(open.keySet());
        }
        keys.forEach(this::finish);
    }

    private void finish(Key key) {
        AlertPost post;
        synchronized (this) {
            post = open.remove(key);
        }
        if (post != null) {
            finished.accept(post);
        }
    }
}
