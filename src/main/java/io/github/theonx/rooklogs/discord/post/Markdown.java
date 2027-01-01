package io.github.theonx.rooklogs.discord.post;

import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Text;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Text for Discord. What a player, a client or an anticheat supplies is never formatting, a link or a ping. */
final class Markdown {

    private static final Pattern SPECIAL = Pattern.compile("[\\\\*_~`|<>\\[\\]():#@/]");

    private Markdown() {}

    static String escape(String text, int max) {
        return SPECIAL.matcher(shorten(text, max)).replaceAll("\\\\$0");
    }

    static String code(String text, int max) {
        return "`" + inCode(text, max) + "`";
    }

    static String inCode(String text, int max) {
        return shorten(text, max).replace('`', '\'');
    }

    private static String shorten(String text, int max) {
        String line = Text.clean(text, max);
        return text.length() > max ? line + "…" : line;
    }

    static String row(String label, String value) {
        return "\n**" + label + "** " + value;
    }

    static String optionalRow(String label, String value, int max) {
        return value.isBlank() ? "" : row(label, escape(value, max));
    }

    static String client(Client client) {
        List<String> parts = new ArrayList<>();
        parts.add(escape(client.version(), 32));
        parts.add(escape(client.brand(), 64));
        parts.add(client.ping() == null ? "" : client.ping() + " ms");
        parts.removeIf(String::isBlank);
        return String.join(", ", parts);
    }

    static String footer(String server, long time) {
        return "-# " + escape(server, 64) + " · <t:" + time / 1_000 + ":f>";
    }

    static String length(Duration length) {
        String seconds = "%02d".formatted(length.toSecondsPart());
        return length.toHours() == 0
                ? length.toMinutes() + ":" + seconds
                : length.toHours() + ":%02d:".formatted(length.toMinutesPart()) + seconds;
    }

    static String size(long bytes) {
        return bytes < 1024 * 1024
                ? Math.max(1, bytes / 1024) + " KiB"
                : String.format(Locale.ROOT, "%.1f MiB", bytes / 1024.0 / 1024.0);
    }
}
