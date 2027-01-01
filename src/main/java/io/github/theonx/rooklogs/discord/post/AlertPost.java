package io.github.theonx.rooklogs.discord.post;

import com.google.gson.JsonArray;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.list.Format;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The alerts of one player within a short time, one line for each check. */
public final class AlertPost {

    private static final int MAX_CHECKS = 10;

    private final Map<String, Alert> byCheck = new LinkedHashMap<>();
    private Alert last;

    public AlertPost(Alert first) {
        this.last = first;
        byCheck.put(first.check(), first);
    }

    public void add(Alert alert) {
        last = alert;
        byCheck.merge(alert.check(), alert, Alert::and);
    }

    public JsonArray on(String server) {
        StringBuilder checks = new StringBuilder("### " + title());
        byCheck.values().stream().limit(MAX_CHECKS).forEach(alert -> checks.append(line(alert)));
        if (byCheck.size() > MAX_CHECKS) {
            checks.append("\nand ").append(byCheck.size() - MAX_CHECKS).append(" more");
        }
        return Components.list(Components.box(Components.GOLD, List.of(
                Components.withHead(last.player(), checks.toString()),
                Components.text("-# " + Markdown.client(last.client()) + "\n" + Markdown.footer(server, last.time())))));
    }

    private String title() {
        String player = Markdown.escape(last.playerName(), 32);
        return last.side() == Side.ROOK ? player : player + " (" + Format.name(last.side()) + ")";
    }

    private static String line(Alert alert) {
        String details = alert.details().isBlank() ? "" : "\n" + Markdown.escape(alert.details(), 80);
        String level = alert.level() == null ? "" : ", level " + Format.level(alert.level());
        return "\n**" + Markdown.escape(alert.check(), 64) + "** ×" + alert.count() + level + details;
    }
}
