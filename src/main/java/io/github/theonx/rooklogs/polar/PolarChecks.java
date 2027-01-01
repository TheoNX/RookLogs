package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.entry.Check;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The checks of Polar, the same from its events and from the tables of PolarLogs. */
final class PolarChecks {

    private static final char TYPE_END = '.';
    private static final String SEPARATOR = ",";

    private PolarChecks() {}

    static Check local(String type, String name) {
        String typeName = words(type);
        String shown = name.isBlank() || name.equalsIgnoreCase(typeName) ? typeName : typeName + " (" + name + ")";
        return new Check((type + TYPE_END + name).toLowerCase(Locale.ROOT), Check.OWN, shown);
    }

    static Check cloud(Collection<String> types) {
        List<String> sorted = types.stream().sorted().toList();
        return new Check(
                String.join(SEPARATOR, sorted).toLowerCase(Locale.ROOT),
                Check.OWN,
                sorted.stream().map(PolarChecks::words).collect(Collectors.joining(", ")));
    }

    /** Polar's own names of what the check is made of, such as {@code REACH}. */
    static List<String> types(Check check) {
        int end = check.key().indexOf(TYPE_END);
        String types = end < 0 ? check.key() : check.key().substring(0, end);
        return List.of(types.toUpperCase(Locale.ROOT).split(SEPARATOR));
    }

    private static String words(String constant) {
        return Arrays.stream(constant.split("_"))
                .filter(word -> !word.isEmpty())
                .map(word -> word.charAt(0) + word.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }
}
