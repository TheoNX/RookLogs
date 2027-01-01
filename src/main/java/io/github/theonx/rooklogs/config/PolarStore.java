package io.github.theonx.rooklogs.config;

/** Which entries of Polar are stored. */
public enum PolarStore {
    OFF,
    /** What PolarLogs on the same server does not store itself. */
    AUTO,
    ALWAYS;

    static PolarStore read(Section section) throws InvalidConfigException {
        String store = section.word("store", "auto");
        return switch (store) {
            // YAML reads an unquoted off as false
            case "off", "false" -> OFF;
            case "auto" -> AUTO;
            case "always" -> ALWAYS;
            default -> throw section.invalid("store", "is \"" + store + "\", it has to be off, auto or always");
        };
    }
}
