package io.github.theonx.rooklogs.list;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Format {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z", Locale.ROOT).withZone(ZoneId.systemDefault());

    private Format() {}

    static String time(long millis) {
        return TIME.format(Instant.ofEpochMilli(millis));
    }

    public static String ago(long millis, long now) {
        return duration(Math.max(0, now - millis)) + " ago";
    }

    public static String duration(long millis) {
        Duration duration = Duration.ofMillis(millis);
        if (duration.toDays() > 0) {
            return duration.toDays() + "d";
        }
        if (duration.toHours() > 0) {
            return duration.toHours() + "h";
        }
        return duration.toMinutes() > 0 ? duration.toMinutes() + "m" : duration.toSeconds() + "s";
    }

    public static String level(double level) {
        return BigDecimal.valueOf(level).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    public static String name(Enum<?> word) {
        return word.name().charAt(0) + word.name().substring(1).toLowerCase(Locale.ROOT);
    }
}
