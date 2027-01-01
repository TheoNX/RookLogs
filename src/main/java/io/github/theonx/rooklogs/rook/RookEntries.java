package io.github.theonx.rooklogs.rook;

import ac.rook.api.alert.RookPluginAlert;
import ac.rook.api.check.RookCheck;
import ac.rook.api.check.event.RookFlaggedEvent;
import ac.rook.api.punishment.RookPunishmentType;
import ac.rook.api.punishment.event.RookCheckPunishmentEvent;
import ac.rook.api.punishment.event.RookExternalPunishmentEvent;
import ac.rook.api.punishment.event.RookPluginPunishmentEvent;
import ac.rook.api.user.RookUser;
import ac.rook.api.user.event.RookDisconnectEvent;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Turns Rook's events into entries. */
final class RookEntries {

    private static final String PLUGIN = "plugin";

    private RookEntries() {}

    static Flag flag(RookFlaggedEvent event, long now) {
        RookUser user = event.user();
        return new Flag(
                Side.ROOK,
                randomId(),
                user.uuid(),
                user.name(),
                now,
                check(event.check()),
                Flag.Kind.FLAG,
                (double) event.violations(),
                1,
                event.alerts(),
                event.reason(),
                event.details(),
                client(user));
    }

    static Punishment punishment(RookCheckPunishmentEvent event, long now) {
        return new Punishment(
                Side.ROOK,
                randomId(),
                event.user().uuid(),
                event.user().name(),
                now,
                kind(event.type()),
                check(event.check()),
                (double) event.violations(),
                event.reason(),
                event.details(),
                event.command(),
                "",
                "",
                null,
                client(event.user()));
    }

    static Punishment punishment(RookPluginPunishmentEvent event, long now) {
        RookPluginAlert alert = event.alert();
        return new Punishment(
                Side.ROOK,
                randomId(),
                event.user().uuid(),
                event.user().name(),
                now,
                kind(event.type()),
                new Check(alert.name(), PLUGIN, alert.name()),
                (double) alert.violations(),
                alert.reason(),
                alert.details(),
                event.command(),
                event.plugin().getName(),
                "",
                null,
                client(event.user()));
    }

    static Punishment punishment(RookExternalPunishmentEvent event, long now) {
        return new Punishment(
                Side.ROOK,
                randomId(),
                event.user().uuid(),
                event.user().name(),
                now,
                kind(event.type()),
                null,
                null,
                event.reason(),
                "",
                "",
                event.source(),
                event.issuedBy().orElse(""),
                event.duration().map(Duration::toMillis).orElse(null),
                client(event.user()));
    }

    static Punishment disconnect(RookDisconnectEvent event, long now) {
        return new Punishment(
                Side.ROOK,
                randomId(),
                event.user().uuid(),
                event.user().name(),
                now,
                Punishment.Kind.DISCONNECT,
                null,
                null,
                words(event.reason()),
                event.details(),
                "",
                "",
                "",
                null,
                client(event.user()));
    }

    // unique is enough, and a secure random would slow down the player's connection
    private static UUID randomId() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new UUID(random.nextLong(), random.nextLong());
    }

    private static Check check(RookCheck check) {
        return new Check(check.id(), Check.OWN, check.name());
    }

    static Client client(RookUser user) {
        Integer ping = user.latency().map(latency -> Math.toIntExact(latency.toMillis())).orElse(null);
        return new Client(user.clientVersion().name(), user.brand().orElse(""), ping);
    }

    private static Punishment.Kind kind(RookPunishmentType type) {
        return switch (type) {
            case WARNING -> Punishment.Kind.WARNING;
            case MUTE -> Punishment.Kind.MUTE;
            case KICK -> Punishment.Kind.KICK;
            case BAN -> Punishment.Kind.BAN;
            default -> Punishment.Kind.OTHER;
        };
    }

    private static String words(Enum<?> constant) {
        String words = constant.name().replace('_', ' ');
        return words.charAt(0) + words.substring(1).toLowerCase(Locale.ROOT);
    }
}
