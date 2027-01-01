package io.github.theonx.rooklogs.discord.send;

import io.github.theonx.rooklogs.database.WebhookLimits;
import io.github.theonx.rooklogs.database.WebhookLimits.Limit;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;

/** How large a file one webhook takes. Discord does not tell, so it is learned from the files it refuses. */
final class UploadLimit {

    private static final long MIB = 1024 * 1024;
    static final long LOWEST = 20 * MIB;
    static final long MIDDLE = 50 * MIB;
    static final long HIGHEST = 100 * MIB;
    private static final Duration TRUSTED = Duration.ofDays(7);

    private final WebhookLimits stored;
    private final long webhookId;
    // for as long as the database is away
    private Optional<Limit> last = Optional.empty();

    UploadLimit(WebhookLimits stored, long webhookId) {
        this.stored = stored;
        this.webhookId = webhookId;
    }

    boolean allows(long bytes) {
        return bytes <= LOWEST || bytes <= known().map(Limit::bytes).orElse(HIGHEST);
    }

    /** Empty where no file was refused in the last days, as the server may have gained boosts since. */
    synchronized Optional<Limit> known() {
        try {
            last = stored.find(webhookId);
        } catch (SQLException _) {
            // the last one is still the best guess
        }
        long oldest = System.currentTimeMillis() - TRUSTED.toMillis();
        return last.filter(limit -> limit.learnedAt() > oldest);
    }

    void refused(long bytes) {
        learned(bytes > HIGHEST ? HIGHEST : bytes > MIDDLE ? MIDDLE : LOWEST);
    }

    synchronized void learned(long bytes) {
        Limit limit = new Limit(bytes, System.currentTimeMillis());
        last = Optional.of(limit);
        try {
            stored.save(webhookId, limit);
        } catch (SQLException _) {
            // it is learned again after a restart
        }
    }
}
