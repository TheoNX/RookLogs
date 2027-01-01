package io.github.theonx.rooklogs.rook;

import ac.rook.api.RookApi;
import ac.rook.api.alert.event.RookCheckAlertEvent;
import ac.rook.api.check.event.RookFlaggedEvent;
import ac.rook.api.event.RookEvent;
import ac.rook.api.event.RookEvents;
import ac.rook.api.event.RookListener;
import ac.rook.api.event.RookPriority;
import ac.rook.api.punishment.event.RookCheckPunishmentEvent;
import ac.rook.api.punishment.event.RookExternalPunishmentEvent;
import ac.rook.api.punishment.event.RookPluginPunishmentEvent;
import ac.rook.api.recording.event.RookRecordingDiscardEvent;
import ac.rook.api.recording.event.RookRecordingSaveEvent;
import ac.rook.api.setting.event.RookReloadEvent;
import ac.rook.api.user.RookUser;
import ac.rook.api.user.event.RookDisconnectEvent;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.polar.PolarPunishments;
import io.github.theonx.rooklogs.polar.PolarPunishments.Recent;
import java.time.Duration;
import java.util.Optional;
import org.bukkit.plugin.Plugin;

/** Stores and posts what Rook does once nobody can cancel it any more. */
final class RookEventListener {

    private static final Duration COMBINE = Duration.ofSeconds(1);

    private final Plugin plugin;
    private final RookEvents events;
    private final RecordedPlayers recorded;
    private final PolarPunishments polarPunishments;
    private final RookWebhooks webhooks;
    private final Database database;
    private final Discord discord;

    RookEventListener(
            Plugin plugin,
            RookApi rook,
            RecordedPlayers recorded,
            PolarPunishments polarPunishments,
            RookWebhooks webhooks,
            Database database,
            Discord discord) {
        this.plugin = plugin;
        this.events = rook.events();
        this.recorded = recorded;
        this.polarPunishments = polarPunishments;
        this.webhooks = webhooks;
        this.database = database;
        this.discord = discord;
    }

    void register() {
        listen(RookFlaggedEvent.class, event -> add(RookEntries.flag(event, now())));
        listen(RookCheckPunishmentEvent.class, event -> add(event.user(), RookEntries.punishment(event, now())));
        listen(RookPluginPunishmentEvent.class, event -> add(event.user(), RookEntries.punishment(event, now())));
        listen(RookExternalPunishmentEvent.class, this::addExternal);
        listen(RookDisconnectEvent.class, event -> add(event.user(), RookEntries.disconnect(event, now())));
        listen(RookCheckAlertEvent.class, event -> discord.alert(RookPostEntries.alert(event, now())));
        listen(RookRecordingSaveEvent.class, this::saved);
        listen(RookRecordingDiscardEvent.class, this::discarded);
        listen(RookReloadEvent.class, _ -> discord.rookPosts(webhooks.read()));
    }

    private void add(Flag flag) {
        database.add(flag, COMBINE);
        discord.flag(flag);
    }

    private void add(RookUser user, Punishment punishment) {
        database.add(punishment);
        discord.punishment(punishment, recorded.contains(user));
    }

    // a punishment of Polar runs a command, which Rook may see as one of another plugin
    private void addExternal(RookExternalPunishmentEvent event) {
        Punishment punishment = RookEntries.punishment(event, now());
        Optional<Recent> polars = polarPunishments.takeBehind(punishment);
        if (polars.isEmpty()) {
            add(event.user(), punishment);
        } else if (!polars.get().isStored()) {
            database.add(punishment);
        }
    }

    private void saved(RookRecordingSaveEvent event) {
        polarPunishments.takeUnsaved(event.user().uuid());
        discord.recording(RookPostEntries.recording(event));
    }

    // Rook only saves by itself what it punished
    private void discarded(RookRecordingDiscardEvent event) {
        polarPunishments.takeUnsaved(event.user().uuid())
                .filter(_ -> !event.saved())
                .ifPresent(punishment -> event.save(plugin, "Polar " + punishment.kind().stored()));
    }

    private <E extends RookEvent> void listen(Class<E> type, RookListener<E> listener) {
        events.listen(plugin, type).priority(RookPriority.MONITOR).ignoreCancelled().subscribe(listener);
    }

    private static long now() {
        return System.currentTimeMillis();
    }
}
