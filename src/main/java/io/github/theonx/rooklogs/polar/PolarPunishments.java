package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.entry.Punishment;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The last punishment of each player by Polar, as Rook sees its command and has its recording. */
public final class PolarPunishments {

    private static final long SAME = Duration.ofSeconds(5).toMillis();
    private static final long FORGET = Duration.ofDays(1).toMillis();

    /** {@code isStored}: RookLogs has stored it, and not only PolarLogs. */
    public record Recent(Punishment punishment, boolean isStored) {}

    private final Map<UUID, Recent> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Punishment> unsaved = new ConcurrentHashMap<>();

    void add(Punishment punishment, boolean isStored, boolean isRecorded) {
        long oldest = punishment.createdAt() - FORGET;
        byPlayer.values().removeIf(recent -> recent.punishment().createdAt() < oldest);
        unsaved.values().removeIf(old -> old.createdAt() < oldest);
        byPlayer.put(punishment.player(), new Recent(punishment, isStored));
        if (isRecorded) {
            unsaved.put(punishment.player(), punishment);
        }
    }

    /** The one whose command another plugin carried out. It is only behind the first that follows it. */
    public Optional<Recent> takeBehind(Punishment external) {
        return Optional.ofNullable(byPlayer.get(external.player()))
                .filter(recent -> isBehind(recent.punishment(), external))
                .filter(recent -> byPlayer.remove(external.player(), recent));
    }

    // a ban plugin that Rook does not know only shows as the kick of its ban
    private static boolean isBehind(Punishment polars, Punishment external) {
        long later = external.createdAt() - polars.createdAt();
        return later >= 0
                && later <= SAME
                && (external.kind() == polars.kind()
                        || external.kind() == Punishment.Kind.KICK && polars.kind() == Punishment.Kind.BAN);
    }

    /** The one whose recording is about to be lost. */
    public Optional<Punishment> takeUnsaved(UUID player) {
        return Optional.ofNullable(unsaved.remove(player));
    }
}
