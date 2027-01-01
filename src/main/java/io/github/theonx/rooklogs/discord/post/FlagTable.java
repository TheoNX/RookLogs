package io.github.theonx.rooklogs.discord.post;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Checks and how often each flagged, in columns, the most frequent first. */
final class FlagTable {

    private static final int MAX_ROWS = 8;
    private static final int LONGEST_NAME = 40;
    private static final int LONGEST_DETAILS = 60;

    private FlagTable() {}

    static int total(List<FlagCount> flags) {
        return flags.stream().mapToInt(FlagCount::count).sum();
    }

    static String of(List<FlagCount> flags) {
        List<FlagCount> shown = flags.stream()
                .sorted(Comparator.comparingInt(FlagCount::count).reversed())
                .limit(MAX_ROWS)
                .toList();
        int name = longest(shown.stream().map(FlagTable::name).toList());
        int count = longest(shown.stream().map(FlagTable::count).toList());
        String rows = shown.stream()
                .map(flag -> (pad(name(flag), name) + "  " + pad(count(flag), count) + "  "
                        + Markdown.inCode(flag.details(), LONGEST_DETAILS)).stripTrailing())
                .collect(Collectors.joining("\n"));
        int more = flags.size() - shown.size();
        return "```\n" + rows + (more == 0 ? "" : "\nand " + more + " more") + "\n```";
    }

    private static String name(FlagCount flag) {
        return Markdown.inCode(flag.check(), LONGEST_NAME);
    }

    private static String count(FlagCount flag) {
        return "×" + flag.count();
    }

    private static int longest(List<String> texts) {
        return texts.stream().mapToInt(String::length).max().orElse(0);
    }

    private static String pad(String text, int length) {
        return text + " ".repeat(length - text.length());
    }
}
