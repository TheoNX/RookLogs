package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.config.DiscordConfig;
import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.discord.SentPunishments.Sent;
import io.github.theonx.rooklogs.discord.post.Alert;
import io.github.theonx.rooklogs.discord.post.AlertPost;
import io.github.theonx.rooklogs.discord.post.PunishmentPost;
import io.github.theonx.rooklogs.discord.post.Recording;
import io.github.theonx.rooklogs.discord.send.Message;
import io.github.theonx.rooklogs.discord.send.Webhook;
import io.github.theonx.rooklogs.discord.send.Webhooks;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** The posts to Discord, as the rest of the plugin uses them. */
public final class Discord implements AutoCloseable {

    /** Why a kind is posted or not. */
    public enum State {
        ON,
        OFF,
        POSTED_BY_ROOK,
        POSTED_BY_POLARLOGS,
        NO_WEBHOOK,
        REFUSED
    }

    private final Webhooks webhooks;
    private final PostRules rules;
    private final Outbox outbox;
    private final UploadFolder uploads;
    private final RecordingPosts recordings;
    private final Supplier<String> server;
    private final Log log;
    private final RecentFlags recentFlags = new RecentFlags();
    private final SentPunishments sentPunishments = new SentPunishments();
    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(
            1, Thread.ofPlatform().name("RookLogs posts").daemon().factory());
    private final OpenAlerts openAlerts;

    public Discord(
            DiscordConfig config,
            RookPosts rookPosts,
            Webhooks webhooks,
            Path uploadFolder,
            Supplier<String> server,
            Duration combineAlerts,
            Log log) {
        this.webhooks = webhooks;
        this.server = server;
        this.log = log;
        this.rules = new PostRules(config, rookPosts, webhooks);
        this.outbox = new Outbox(rules, webhooks);
        this.uploads = new UploadFolder(uploadFolder);
        this.recordings = new RecordingPosts(rules, outbox, sentPunishments, uploads, server, log);
        this.openAlerts = new OpenAlerts(worker, combineAlerts, this::post);
    }

    public void start() {
        try {
            uploads.clear();
        } catch (IOException failure) {
            log.error().accept("Failed to empty the folder for uploads: " + failure);
        }
        rules.start();
        worker.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        worker.setRejectedExecutionHandler(Discord::cancel);
        worker.scheduleAtFixedRate(
                () -> recentFlags.forgetOld(System.currentTimeMillis()), 1, 1, TimeUnit.MINUTES);
    }

    // what comes while the server stops is left out, and nobody may wait for it
    private static void cancel(Runnable task, ThreadPoolExecutor stopped) {
        if (task instanceof Future<?> future) {
            future.cancel(false);
        }
    }

    public void reload(DiscordConfig changed) {
        rules.change(changed);
    }

    public void rookPosts(RookPosts changed) {
        rules.change(changed);
    }

    public void polarLogsPosts(Set<PostKind> changed) {
        rules.changePolarLogs(changed);
    }

    public State state(PostKind kind, Side side) {
        return rules.state(kind, side);
    }

    public Map<WebhookAddress, Webhook> webhooks() {
        return webhooks.all();
    }

    public void flag(Flag flag) {
        recentFlags.add(flag);
    }

    public void alert(Alert alert) {
        alert(alert, false);
    }

    public void alert(Alert alert, boolean isPostedByPolarLogs) {
        if (rules.includes(alert, isPostedByPolarLogs)) {
            openAlerts.add(alert);
        }
    }

    public void punishment(Punishment punishment, boolean isRecorded) {
        punishment(punishment, isRecorded, false);
    }

    /** Returns at once, as it is called on the player's connection. */
    public void punishment(Punishment punishment, boolean isRecorded, boolean isPostedByPolarLogs) {
        if (rules.includes(punishment, isPostedByPolarLogs)) {
            rules.address(PostKind.PUNISHMENTS)
                    .ifPresent(address -> worker.execute(() -> post(punishment, isRecorded, address)));
        }
    }

    /** Waits until the file is safe from being deleted. */
    public void recording(Recording recording) {
        try {
            worker.submit(() -> recordings.add(recording)).get();
        } catch (CancellationException _) {
            // the server stops
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException failure) {
            log.error().accept("Failed to post a recording of " + recording.playerName() + ": " + failure.getCause());
        }
    }

    private void post(Punishment punishment, boolean isRecorded, WebhookAddress address) {
        PunishmentPost post = new PunishmentPost(
                punishment,
                recentFlags.of(punishment.side(), punishment.player(), punishment.createdAt()),
                server.get(),
                isRecorded && state(PostKind.RECORDINGS, Side.ROOK) != State.OFF);
        Message message = new Message();
        sentPunishments.add(new Sent(post, message, address));
        outbox.post(PostKind.PUNISHMENTS, address, message, post.first(), null);
    }

    private void post(AlertPost alerts) {
        rules.address(PostKind.ALERTS).ifPresent(address ->
                outbox.post(PostKind.ALERTS, address, new Message(), alerts.on(server.get()), null));
    }

    @Override
    public void close() {
        worker.shutdown();
        try {
            worker.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
        openAlerts.finishAll();
        webhooks.close();
    }
}
