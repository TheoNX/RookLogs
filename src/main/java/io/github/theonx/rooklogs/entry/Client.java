package io.github.theonx.rooklogs.entry;

import org.jspecify.annotations.Nullable;

public record Client(String version, String brand, @Nullable Integer ping) {

    public static final Client UNKNOWN = new Client("", "", null);

    public Client {
        version = Text.clean(version, 32);
        brand = Text.clean(brand, 64);
    }
}
