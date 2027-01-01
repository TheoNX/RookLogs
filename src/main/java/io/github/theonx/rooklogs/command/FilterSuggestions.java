package io.github.theonx.rooklogs.command;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.list.FilterKey;
import io.github.theonx.rooklogs.list.Filters;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

final class FilterSuggestions {

    private FilterSuggestions() {}

    static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder) {
        String typed = builder.getRemaining();
        int start = typed.lastIndexOf(' ') + 1;
        String word = typed.substring(start).toLowerCase(Locale.ROOT);
        String before = " " + typed.substring(0, start).toLowerCase(Locale.ROOT);
        SuggestionsBuilder atWord = builder.createOffset(builder.getStart() + start);
        Arrays.stream(FilterKey.values())
                .filter(key -> !before.contains(" " + key.word() + ":"))
                .flatMap(key -> suggestions(key, word))
                .filter(suggestion -> suggestion.startsWith(word))
                .forEach(atWord::suggest);
        if (Filters.VERBOSE.startsWith(word) && !before.contains(" " + Filters.VERBOSE + " ")) {
            atWord.suggest(Filters.VERBOSE);
        }
        return atWord.buildFuture();
    }

    private static Stream<String> suggestions(FilterKey key, String word) {
        String prefix = key.word() + ":";
        return word.startsWith(prefix) ? values(key).map(value -> prefix + value) : Stream.of(prefix);
    }

    private static Stream<String> values(FilterKey key) {
        return switch (key) {
            case FROM -> Arrays.stream(Side.values()).map(Side::table);
            case TIME -> List.of("1h", "1d", "7d", "30d", "14d-7d").stream();
            case TYPE -> Filters.KINDS.stream();
            case FLAGS -> Stream.of(Filters.ALL_FLAGS);
            case CHECK, SERVER, LEVEL -> Stream.empty();
        };
    }
}
