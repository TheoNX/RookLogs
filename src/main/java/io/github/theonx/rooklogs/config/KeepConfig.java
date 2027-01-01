package io.github.theonx.rooklogs.config;

import java.time.Duration;

public record KeepConfig(int flagDays, int punishmentDays) {

    private static final int DEFAULT_FLAG_DAYS = 90;
    private static final int FOREVER = 0;
    private static final int MAX_DAYS = 36_500;

    static KeepConfig read(Section section) throws InvalidConfigException {
        return new KeepConfig(
                section.number("flags", DEFAULT_FLAG_DAYS, MAX_DAYS),
                section.number("punishments", FOREVER, MAX_DAYS));
    }

    public boolean flagsForever() {
        return flagDays == FOREVER;
    }

    public boolean punishmentsForever() {
        return punishmentDays == FOREVER;
    }

    public long oldestFlag(long now) {
        return now - Duration.ofDays(flagDays).toMillis();
    }

    public long oldestPunishment(long now) {
        return now - Duration.ofDays(punishmentDays).toMillis();
    }
}
