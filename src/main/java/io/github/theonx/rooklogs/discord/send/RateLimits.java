package io.github.theonx.rooklogs.discord.send;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/** What Discord's answers said about the limits of one webhook, so that a request waits before it is refused. */
final class RateLimits {

    private static final int LONGEST_JITTER_MILLIS = 250;

    private static final class Bucket {
        private int remaining = 1;
        private long resetsAt = System.nanoTime();
    }

    private final GlobalLimit global;
    private final Map<String, String> bucketOfRoute = new HashMap<>();
    private final Map<String, Bucket> buckets = new HashMap<>();

    RateLimits(GlobalLimit global) {
        this.global = global;
    }

    void acquire(String route) throws InterruptedException {
        for (long wait = tryAcquire(route); wait > 0; wait = tryAcquire(route)) {
            TimeUnit.NANOSECONDS.sleep(wait);
        }
    }

    private synchronized long tryAcquire(String route) {
        Bucket bucket = bucket(route);
        long untilReset = bucket.resetsAt - System.nanoTime();
        long wait = Math.max(global.nanosLeft(), bucket.remaining > 0 ? 0 : untilReset);
        if (wait <= 0) {
            bucket.remaining = Math.max(0, bucket.remaining - 1);
        }
        return wait;
    }

    synchronized void learn(String route, Answer answer) {
        answer.headers().firstValue("X-RateLimit-Bucket").ifPresent(name -> bucketOfRoute.put(route, name));
        Bucket bucket = bucket(route);
        if (answer.isRateLimited()) {
            limited(bucket, answer);
            return;
        }
        bucket.remaining = answer.headers().firstValueAsLong("X-RateLimit-Remaining").isPresent()
                ? (int) answer.headers().firstValueAsLong("X-RateLimit-Remaining").getAsLong()
                : 1;
        bucket.resetsAt = System.nanoTime()
                + answer.after("X-RateLimit-Reset-After").orElse(Duration.ZERO).toNanos();
    }

    // several servers may use one webhook, and would all come back in the same moment
    private void limited(Bucket bucket, Answer answer) {
        Duration wait = answer.retryAfter().plusMillis(ThreadLocalRandom.current().nextInt(LONGEST_JITTER_MILLIS));
        if (answer.headers().firstValue("X-RateLimit-Global").isPresent()) {
            global.waitFor(wait);
            return;
        }
        bucket.remaining = 0;
        bucket.resetsAt = System.nanoTime() + wait.toNanos();
    }

    private Bucket bucket(String route) {
        return buckets.computeIfAbsent(bucketOfRoute.getOrDefault(route, route), _ -> new Bucket());
    }
}
