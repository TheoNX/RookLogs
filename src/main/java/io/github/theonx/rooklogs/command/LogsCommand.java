package io.github.theonx.rooklogs.command;

import static io.github.theonx.rooklogs.message.Messages.value;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.list.Filters;
import io.github.theonx.rooklogs.list.InvalidFilterException;
import io.github.theonx.rooklogs.list.ListMessage;
import io.github.theonx.rooklogs.list.OverviewMessage;
import io.github.theonx.rooklogs.message.Messages;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.EnumSet;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

/** The list below another word, such as {@code /ac logs} for both anticheats. */
final class LogsCommand {

    private static final String PLAYER = "player";
    private static final String FILTERS = "filters";

    private final Search search;
    private final Messages messages;
    private final String word;
    private final String command;
    private final Set<Side> sides;

    LogsCommand(Search search, Messages messages, String parent, String word, Set<Side> sides) {
        this.search = search;
        this.messages = messages;
        this.word = word;
        this.command = "/" + parent + " " + word;
        this.sides = sides;
    }

    LiteralArgumentBuilder<CommandSourceStack> builder() {
        return Commands.literal(word)
                .requires(this::isAllowed)
                .then(Commands.literal("info").requires(this::isAllowed).then(player().executes(this::showOverview)))
                .then(player()
                        .requires(this::isAllowed)
                        .executes(context -> showList(context, ""))
                        .then(Commands.argument(FILTERS, StringArgumentType.greedyString())
                                .suggests((context, builder) -> FilterSuggestions.suggest(builder))
                                .executes(context -> showList(
                                        context, StringArgumentType.getString(context, FILTERS)))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> player() {
        return Commands.argument(PLAYER, StringArgumentType.string()).suggests(PlayerSuggestions::suggest);
    }

    boolean isAllowed(CommandSourceStack source) {
        return !visible(source.getSender()).isEmpty();
    }

    private Set<Side> visible(CommandSender sender) {
        EnumSet<Side> visible = EnumSet.noneOf(Side.class);
        for (Side side : sides) {
            if (sender.hasPermission("rooklogs." + side.table())) {
                visible.add(side);
            }
        }
        return visible;
    }

    private int showList(CommandContext<CommandSourceStack> context, String text) {
        CommandSender sender = context.getSource().getSender();
        Set<Side> visible = visible(sender);
        Filters filters;
        try {
            filters = Filters.parse(text);
        } catch (InvalidFilterException invalid) {
            sender.sendMessage(invalid(invalid));
            return 0;
        }
        if (filters.side().isPresent() && !visible.contains(filters.side().get())) {
            sender.sendMessage(messages.get("error.other-side", value("side", filters.side().get().table())));
            return 0;
        }
        search.start(sender, messages, StringArgumentType.getString(context, PLAYER), visible, (list, player) -> {
            long now = System.currentTimeMillis();
            return new ListMessage(messages, command, now).page(list.page(player, visible, filters, now));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int showOverview(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        Set<Side> visible = visible(sender);
        search.start(sender, messages, StringArgumentType.getString(context, PLAYER), visible, (list, player) ->
                new OverviewMessage(messages, command, System.currentTimeMillis())
                        .overview(list.overview(player, visible)));
        return Command.SINGLE_SUCCESS;
    }

    private Component invalid(InvalidFilterException invalid) {
        return invalid.key()
                .map(key -> messages.get(
                        "error.invalid-filter", value("filter", key.word()), value("value", invalid.value())))
                .orElseGet(() -> messages.get("error.unknown-filter", value("value", invalid.value())));
    }
}
