package io.github.theonx.rooklogs.list;

import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Such as 7d for the last week, or 30d-7d for the three weeks before it. */
record TimeRange(Duration from, @Nullable Duration until) {

    private static final Pattern RANGE = Pattern.compile("(\\d{1,5})([mhdw])(?:-(\\d{1,5})([mhdw]))?");

    static Optional<TimeRange> parse(String text) {
        Matcher matcher = RANGE.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        Duration from = duration(matcher.group(1), matcher.group(2));
        if (matcher.group(3) == null) {
            return Optional.of(new TimeRange(from, null));
        }
        Duration until = duration(matcher.group(3), matcher.group(4));
        return from.compareTo(until) > 0 ? Optional.of(new TimeRange(from, until)) : Optional.empty();
    }

    private static Duration duration(String amount, String unit) {
        long number = Long.parseLong(amount);
        return switch (unit) {
            case "m" -> Duration.ofMinutes(number);
            case "h" -> Duration.ofHours(number);
            case "d" -> Duration.ofDays(number);
            default -> Duration.ofDays(7 * number);
        };
    }
}
