package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.entry.Check;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** An empty text or set, or null, does not filter. */
public record EntryFilter(
        String check,
        String server,
        Set<String> kinds,
        @Nullable Double minLevel,
        @Nullable Long from,
        @Nullable Long until,
        boolean alertedOnly) {

    private static final String EXACTLY = "=";

    public static final EntryFilter NONE = new EntryFilter("", "", Set.of(), null, null, null, false);

    boolean matchesServer(String name) {
        return name.equalsIgnoreCase(server);
    }

    /** The {@link #check()} that only matches this one, also where others have the same name. */
    public static String exactly(Check check) {
        return EXACTLY + check.type() + ":" + check.key();
    }

    boolean matchesCheck(Check other) {
        return check.startsWith(EXACTLY)
                ? check.equals(exactly(other))
                : other.name().toLowerCase(Locale.ROOT).contains(check.toLowerCase(Locale.ROOT));
    }
}
