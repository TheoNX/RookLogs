package io.github.theonx.rooklogs.discord.send;

import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.WebhookLimits;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The webhooks of the config. Posts of several kinds to one address share it. */
public final class Webhooks implements AutoCloseable {

    private static final Duration CONNECT = Duration.ofSeconds(10);
    private static final Duration STOP = Duration.ofSeconds(5);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(CONNECT).build();
    private final GlobalLimit globalLimit = new GlobalLimit();
    private final Map<WebhookAddress, Webhook> webhooks = new HashMap<>();
    private final WebhookLimits limits;
    private final Log log;
    private final Duration firstPause;

    public Webhooks(WebhookLimits limits, Log log, Duration firstPause) {
        this.limits = limits;
        this.log = log;
        this.firstPause = firstPause;
    }

    /** Keeps those that stay, with what waits in them, and turns on again what Discord refused. */
    public synchronized void use(Set<WebhookAddress> addresses) {
        List<Webhook> unused = webhooks.entrySet().stream()
                .filter(webhook -> !addresses.contains(webhook.getKey()))
                .map(Map.Entry::getValue)
                .toList();
        webhooks.keySet().retainAll(addresses);
        Thread.ofVirtual().start(() -> close(unused));
        webhooks.values().forEach(Webhook::turnOn);
        for (WebhookAddress address : addresses) {
            webhooks.computeIfAbsent(address, this::open);
        }
    }

    public synchronized Optional<Webhook> find(WebhookAddress address) {
        return Optional.ofNullable(webhooks.get(address));
    }

    public synchronized Map<WebhookAddress, Webhook> all() {
        return Map.copyOf(webhooks);
    }

    private Webhook open(WebhookAddress address) {
        Sender sender = new Sender(http, new RateLimits(globalLimit), firstPause);
        Webhook webhook = new Webhook(address, sender, new UploadLimit(limits, address.id()), log);
        webhook.start();
        return webhook;
    }

    private static void close(Collection<Webhook> webhooks) {
        long end = System.nanoTime() + STOP.toNanos();
        try {
            for (Webhook webhook : webhooks) {
                webhook.close(Duration.ofNanos(Math.max(1_000_000, end - System.nanoTime())));
            }
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        List<Webhook> closing;
        // players are still online, and what they do asks for a webhook
        synchronized (this) {
            closing = List.copyOf(webhooks.values());
            webhooks.clear();
        }
        close(closing);
        http.shutdownNow();
    }
}
