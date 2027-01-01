package io.github.theonx.rooklogs.entry;

public record Check(String key, String type, String name) {

    /** The {@code type} of what an anticheat checks itself, unlike what a plugin reports to it. */
    public static final String OWN = "check";

    public Check {
        key = Text.clean(key, 128);
        type = Text.clean(type, 32);
        name = Text.clean(name, 128);
    }
}
