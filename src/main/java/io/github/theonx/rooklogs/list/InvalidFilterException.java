package io.github.theonx.rooklogs.list;

import java.util.Optional;

public final class InvalidFilterException extends Exception {

    private static final long serialVersionUID = 1L;

    private final transient Optional<FilterKey> key;
    private final String value;

    private InvalidFilterException(Optional<FilterKey> key, String value) {
        super(value);
        this.key = key;
        this.value = value;
    }

    static InvalidFilterException unknown(String word) {
        return new InvalidFilterException(Optional.empty(), word);
    }

    static InvalidFilterException invalid(FilterKey key, String value) {
        return new InvalidFilterException(Optional.of(key), value);
    }

    public Optional<FilterKey> key() {
        return key;
    }

    public String value() {
        return value;
    }
}
