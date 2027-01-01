package io.github.theonx.rooklogs.list;

import static io.github.theonx.rooklogs.message.Messages.part;
import static io.github.theonx.rooklogs.message.Messages.value;

import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.message.Messages;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;

public final class ListMessage {

    private final Messages messages;
    private final String command;
    private final long now;

    /** @param command what the buttons run, without the player, such as {@code /ac logs} */
    public ListMessage(Messages messages, String command, long now) {
        this.messages = messages;
        this.command = command;
        this.now = now;
    }

    public Component page(ListPage page) {
        List<Component> lines = new ArrayList<>();
        lines.add(messages.get("list.title", value("player", page.player().name()), part("sides", sides(page))));
        LineMessage line = new LineMessage(messages, now);
        for (EntryGroup group : page.groups()) {
            lines.add(line.line(group).clickEvent(openCheck(page, group)));
        }
        if (page.groups().isEmpty()) {
            lines.add(messages.get("list.empty"));
        }
        if (page.hidden() > 0) {
            Filters shown = page.filters().with(FilterKey.FLAGS, Filters.ALL_FLAGS);
            lines.add(messages.get("list.hidden", value("count", page.hidden())).clickEvent(run(page, shown)));
        }
        if (page.hasNext() || page.filters().page() > 1) {
            lines.add(pages(page));
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private Component sides(ListPage page) {
        List<Component> buttons = new ArrayList<>();
        if (page.counts().size() > 1) {
            long all = page.counts().keySet().stream().mapToLong(page::shown).sum();
            buttons.add(button(
                    page,
                    messages.get("list.all", value("count", all)),
                    page.filters().without(FilterKey.FROM),
                    page.filters().side().isEmpty()));
        }
        for (Side side : page.counts().keySet()) {
            buttons.add(button(
                    page,
                    messages.get("list.side", value("side", Format.name(side)), value("count", page.shown(side))),
                    page.filters().with(FilterKey.FROM, side.table()),
                    page.filters().side().filter(side::equals).isPresent()));
        }
        return Component.join(JoinConfiguration.separator(messages.get("list.separator")), buttons);
    }

    private Component button(ListPage page, Component text, Filters filters, boolean isSelected) {
        return isSelected
                ? messages.get("list.selected", part("button", text))
                : text.clickEvent(run(page, filters));
    }

    private Component pages(ListPage page) {
        int number = page.filters().page();
        return messages.get(
                "list.pages",
                part("previous", pageButton(page, "list.previous", number - 1, number > 1)),
                value("page", number),
                part("next", pageButton(page, "list.next", number + 1, page.hasNext())));
    }

    private Component pageButton(ListPage page, String key, int number, boolean exists) {
        return exists
                ? messages.get(key).clickEvent(run(page, page.filters().atPage(number)))
                : messages.get("list.no-page");
    }

    private ClickEvent openCheck(ListPage page, EntryGroup group) {
        if (!(group.newest().entry() instanceof Flag flag)) {
            return ClickEvent.copyToClipboard(page.player().uuid().toString());
        }
        return run(page, page.filters()
                .with(FilterKey.FROM, flag.side().table())
                .with(FilterKey.CHECK, EntryFilter.exactly(flag.check()))
                .verbose());
    }

    private ClickEvent run(ListPage page, Filters filters) {
        return ClickEvent.runCommand((command + " " + page.player().uuid() + " " + filters.text()).strip());
    }
}
