package io.github.theonx.rooklogs.list;

import static io.github.theonx.rooklogs.message.Messages.part;
import static io.github.theonx.rooklogs.message.Messages.value;

import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.message.Messages;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.jspecify.annotations.Nullable;

final class LineMessage {

    private final Messages messages;
    private final long now;

    LineMessage(Messages messages, long now) {
        this.messages = messages;
        this.now = now;
    }

    Component line(EntryGroup group) {
        Component line = switch (group.newest().entry()) {
            case Flag flag -> flag(flag);
            case Punishment punishment -> punishment(punishment);
        };
        Component counted = group.count() == 1
                ? line
                : messages.get("list.repeated", part("line", line), value("count", group.count()));
        return counted.hoverEvent(hover(group));
    }

    private Component flag(Flag flag) {
        String time = Format.ago(flag.createdAt(), now);
        String side = Format.name(flag.side());
        if (flag.level() == null) {
            return messages.get(
                    "list.flag-without-level",
                    value("time", time),
                    value("side", side),
                    value("check", flag.check().name()));
        }
        return messages.get(
                "list.flag",
                value("time", time),
                value("side", side),
                value("check", flag.check().name()),
                value("level", Format.level(flag.level())));
    }

    private Component punishment(Punishment punishment) {
        Check check = punishment.check();
        return messages.get(
                "list.punishment",
                value("time", Format.ago(punishment.createdAt(), now)),
                value("side", Format.name(punishment.side())),
                value("kind", Format.name(punishment.kind())),
                value("reason", punishment.reason().isEmpty() && check != null ? check.name() : punishment.reason()));
    }

    private Component hover(EntryGroup group) {
        StoredEntry stored = group.newest();
        List<Component> lines = new ArrayList<>();
        add(lines, "time", Format.time(stored.entry().createdAt()));
        switch (stored.entry()) {
            case Flag flag -> addFlag(lines, flag);
            case Punishment punishment -> addPunishment(lines, punishment);
        }
        add(lines, "server", stored.server());
        if (!group.isAlerted()) {
            lines.add(messages.get("hover.hidden"));
        }
        if (stored.entry() instanceof Flag) {
            lines.add(messages.get("hover.open"));
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private void addFlag(List<Component> lines, Flag flag) {
        add(lines, "kind", Format.name(flag.kind()));
        addCheck(lines, flag, flag.level());
        add(lines, "reason", flag.reason());
        add(lines, "details", flag.details());
        addClient(lines, flag.client());
    }

    private void addPunishment(List<Component> lines, Punishment punishment) {
        add(lines, "kind", Format.name(punishment.kind()));
        addCheck(lines, punishment, punishment.level());
        add(lines, "reason", punishment.reason());
        add(lines, "details", punishment.details());
        add(lines, "command", punishment.command());
        add(lines, "source", punishment.source());
        add(lines, "issued-by", punishment.issuedBy());
        if (punishment.durationMillis() != null) {
            add(lines, "duration", Format.duration(punishment.durationMillis()));
        }
        addClient(lines, punishment.client());
    }

    private void addCheck(List<Component> lines, Entry entry, @Nullable Double level) {
        if (entry.check() != null) {
            add(lines, "check", entry.check().name());
        }
        if (level != null) {
            add(lines, "level", Format.level(level));
        }
    }

    private void addClient(List<Component> lines, Client client) {
        add(lines, "client", (client.version() + " " + client.brand()).strip());
        if (client.ping() != null) {
            add(lines, "ping", client.ping().toString());
        }
    }

    private void add(List<Component> lines, String key, String text) {
        if (!text.isEmpty()) {
            lines.add(messages.get("hover." + key, value("value", text)));
        }
    }
}
