package io.github.theonx.rooklogs.list;

import static io.github.theonx.rooklogs.message.Messages.value;

import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.list.Overview.SideCheck;
import io.github.theonx.rooklogs.message.Messages;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;

public final class OverviewMessage {

    private static final int MAX_CHECKS = 15;

    private final Messages messages;
    private final String command;
    private final long now;

    public OverviewMessage(Messages messages, String command, long now) {
        this.messages = messages;
        this.command = command;
        this.now = now;
    }

    public Component overview(Overview overview) {
        List<Component> lines = new ArrayList<>();
        lines.add(messages.get("overview.title", value("player", overview.player().name())));
        lines.add(messages.get("overview.last-seen", value("time", Format.ago(overview.player().lastSeen(), now))));
        addPunishments(lines, overview);
        addChecks(lines, overview);
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private void addPunishments(List<Component> lines, Overview overview) {
        lines.add(messages.get(
                overview.punishments().isEmpty() ? "overview.no-punishments" : "overview.punishments"));
        LineMessage line = new LineMessage(messages, now);
        overview.punishments().forEach(punishment -> lines.add(line.line(EntryGroup.of(punishment))));
    }

    private void addChecks(List<Component> lines, Overview overview) {
        List<SideCheck> checks = overview.checks();
        lines.add(messages.get(checks.isEmpty() ? "overview.no-checks" : "overview.checks"));
        checks.stream().limit(MAX_CHECKS).forEach(check -> lines.add(check(overview, check)));
        if (checks.size() > MAX_CHECKS) {
            lines.add(messages.get("overview.more", value("count", checks.size() - MAX_CHECKS)));
        }
    }

    private Component check(Overview overview, SideCheck check) {
        Filters filters = Filters.NONE
                .with(FilterKey.FROM, check.side().table())
                .with(FilterKey.CHECK, EntryFilter.exactly(check.count().check()))
                .with(FilterKey.FLAGS, Filters.ALL_FLAGS);
        return messages.get(
                        "overview.check",
                        value("side", Format.name(check.side())),
                        value("check", check.count().check().name()),
                        value("count", check.count().flags()),
                        value("time", Format.ago(check.count().lastFlag(), now)))
                .clickEvent(ClickEvent.runCommand(
                        command + " " + overview.player().uuid() + " " + filters.text()));
    }
}
