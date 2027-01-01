package io.github.theonx.rooklogs.list;

import java.util.Locale;
import java.util.Optional;

public enum FilterKey {
    FROM,
    CHECK,
    TIME,
    SERVER,
    LEVEL,
    TYPE,
    FLAGS;

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<FilterKey> of(String word) {
        for (FilterKey key : values()) {
            if (key.word().equalsIgnoreCase(word)) {
                return Optional.of(key);
            }
        }
        return Optional.empty();
    }
}
