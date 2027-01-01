package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.config.PolarStore;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.discord.post.Alert;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Predicate;

/** Stores and posts what Polar does, unless PolarLogs does it already. */
final class PolarOutput {

    private final Database database;
    private final Discord discord;
    private final Predicate<UUID> isRecorded;
    private final PolarPunishments punishments;
    private volatile PolarStore store = PolarStore.OFF;
    private volatile PolarLogs polarLogs = PolarLogs.NONE;

    PolarOutput(Database database, Discord discord, Predicate<UUID> isRecorded, PolarPunishments punishments) {
        this.database = database;
        this.discord = discord;
        this.isRecorded = isRecorded;
        this.punishments = punishments;
    }

    void change(PolarStore changedStore, PolarLogs changedPolarLogs) {
        store = changedStore;
        polarLogs = changedPolarLogs;
        discord.polarLogsPosts(changedPolarLogs.posts());
    }

    void add(Flag flag, Duration combine) {
        if (isStored(flag)) {
            database.add(flag, combine);
        }
        // Polar detects and mitigates the same moment, which would count twice
        if (flag.kind() != Flag.Kind.MITIGATION) {
            discord.flag(flag);
            discord.alert(alert(flag), polarLogs.posts(flag));
        }
    }

    void add(Punishment punishment, String originalReason) {
        boolean isStored = isStored(punishment)
                || store == PolarStore.AUTO && !PolarLogs.hasRoomFor(originalReason);
        boolean hasRecording = isRecorded.test(punishment.player());
        punishments.add(punishment, isStored, hasRecording);
        if (isStored) {
            database.add(punishment);
        }
        discord.punishment(punishment, hasRecording, polarLogs.posts(punishment));
    }

    Polar.State state() {
        return switch (store) {
            case OFF -> Polar.State.OFF;
            case AUTO -> polarLogs.isStoring() ? Polar.State.STORED_BY_POLARLOGS : Polar.State.STORED;
            case ALWAYS -> Polar.State.STORED;
        };
    }

    private boolean isStored(Entry entry) {
        return switch (store) {
            case OFF -> false;
            case AUTO -> !polarLogs.stores(entry);
            case ALWAYS -> true;
        };
    }

    private static Alert alert(Flag flag) {
        return new Alert(
                flag.side(), flag.player(), flag.playerName(), flag.client(), flag.check().name(), flag.count(),
                flag.level(), flag.details(), flag.createdAt());
    }
}
