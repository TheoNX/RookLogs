package io.github.theonx.rooklogs.list;

import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What was typed after the player. It can be written back as text, for the buttons of the list. */
public record Filters(Map<FilterKey, String> values, boolean isVerbose, int page) {

    public static final Filters NONE = new Filters(Map.of(), false, 1);
    /** Lists every entry on its own, instead of one line for what a check flagged within a minute. */
    public static final String VERBOSE = "-v";
    public static final String ALL_FLAGS = "all";
    public static final Set<String> KINDS = Stream.concat(
                    Arrays.stream(Flag.Kind.values()).map(Flag.Kind::stored),
                    Arrays.stream(Punishment.Kind.values()).map(Punishment.Kind::stored))
            .collect(Collectors.toCollection(TreeSet::new));

    private static final Pattern WORD = Pattern.compile("([a-zA-Z]+):(?:\"((?:[^\"\\\\]|\\\\.)*)\"|(\\S+))|(\\S+)");
    private static final Pattern PLAIN = Pattern.compile("[^\\s\"\\\\]+");
    private static final Pattern ESCAPED = Pattern.compile("\\\\(.)", Pattern.DOTALL);
    private static final Pattern PAGE = Pattern.compile("[1-9]\\d{0,3}");

    public Filters {
        values = Collections.unmodifiableMap(copy(values));
    }

    private static EnumMap<FilterKey, String> copy(Map<FilterKey, String> values) {
        EnumMap<FilterKey, String> copy = new EnumMap<>(FilterKey.class);
        copy.putAll(values);
        return copy;
    }

    public static Filters parse(String text) throws InvalidFilterException {
        EnumMap<FilterKey, String> values = new EnumMap<>(FilterKey.class);
        boolean isVerbose = false;
        int page = 1;
        Matcher words = WORD.matcher(text);
        while (words.find()) {
            String single = words.group(4);
            if (VERBOSE.equalsIgnoreCase(single)) {
                isVerbose = true;
                continue;
            }
            if (single != null) {
                page = page(single);
                continue;
            }
            FilterKey key =
                    FilterKey.of(words.group(1)).orElseThrow(() -> InvalidFilterException.unknown(words.group()));
            String value = words.group(2) != null ? unescape(words.group(2)) : words.group(3);
            if (!isValid(key, value) || values.put(key, value) != null) {
                throw InvalidFilterException.invalid(key, value);
            }
        }
        return new Filters(values, isVerbose, page);
    }

    private static int page(String word) throws InvalidFilterException {
        if (!PAGE.matcher(word).matches()) {
            throw InvalidFilterException.unknown(word);
        }
        return Integer.parseInt(word);
    }

    private static boolean isValid(FilterKey key, String value) {
        return switch (key) {
            case FROM -> side(value).isPresent();
            case CHECK, SERVER -> !value.isBlank();
            case TIME -> TimeRange.parse(value).isPresent();
            case LEVEL -> value.matches("\\d{1,6}(\\.\\d{1,3})?");
            case TYPE -> KINDS.containsAll(kinds(value));
            case FLAGS -> value.equals(ALL_FLAGS);
        };
    }

    private static Optional<Side> side(String value) {
        return Arrays.stream(Side.values()).filter(side -> side.name().equalsIgnoreCase(value)).findFirst();
    }

    private static Set<String> kinds(String value) {
        return Set.copyOf(Arrays.asList(value.toLowerCase(Locale.ROOT).split(",", -1)));
    }

    public Optional<Side> side() {
        return Optional.ofNullable(values.get(FilterKey.FROM)).flatMap(Filters::side);
    }

    public boolean showsHidden() {
        return values.containsKey(FilterKey.FLAGS);
    }

    EntryFilter entryFilter(long now) {
        Optional<TimeRange> time = Optional.ofNullable(values.get(FilterKey.TIME)).flatMap(TimeRange::parse);
        String level = values.get(FilterKey.LEVEL);
        String type = values.get(FilterKey.TYPE);
        return new EntryFilter(
                values.getOrDefault(FilterKey.CHECK, ""),
                values.getOrDefault(FilterKey.SERVER, ""),
                type == null ? Set.of() : kinds(type),
                level == null ? null : Double.valueOf(level),
                time.map(range -> now - range.from().toMillis()).orElse(null),
                time.map(TimeRange::until).map(until -> now - until.toMillis()).orElse(null),
                !showsHidden());
    }

    public Filters with(FilterKey key, String value) {
        EnumMap<FilterKey, String> changed = copy(values);
        changed.put(key, value);
        return new Filters(changed, isVerbose, 1);
    }

    public Filters without(FilterKey key) {
        EnumMap<FilterKey, String> changed = copy(values);
        changed.remove(key);
        return new Filters(changed, isVerbose, 1);
    }

    public Filters atPage(int newPage) {
        return new Filters(values, isVerbose, newPage);
    }

    public Filters verbose() {
        return new Filters(values, true, 1);
    }

    private static String quoteIfNeeded(String value) {
        return PLAIN.matcher(value).matches()
                ? value
                : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String unescape(String quoted) {
        return ESCAPED.matcher(quoted).replaceAll("$1");
    }

    public String text() {
        StringJoiner text = new StringJoiner(" ");
        values.forEach((key, value) -> text.add(key.word() + ":" + quoteIfNeeded(value)));
        if (isVerbose) {
            text.add(VERBOSE);
        }
        if (page > 1) {
            text.add(Integer.toString(page));
        }
        return text.toString();
    }
}
