package io.github.theonx.rooklogs.database.write;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

final class Outage {

    private static final Duration FIRST_WAIT = Duration.ofSeconds(1);
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(30);

    private final Set<String> reasons = new HashSet<>();
    private Duration wait = FIRST_WAIT;

    boolean isNewReason(String reason) {
        return reasons.add(reason);
    }

    Duration nextWait() {
        Duration now = wait;
        Duration doubled = wait.multipliedBy(2);
        wait = doubled.compareTo(LONGEST_WAIT) < 0 ? doubled : LONGEST_WAIT;
        return now;
    }
}
