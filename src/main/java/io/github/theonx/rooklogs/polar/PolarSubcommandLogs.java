package io.github.theonx.rooklogs.polar;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.github.theonx.rooklogs.message.Messages;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jspecify.annotations.Nullable;
import top.polar.api.command.Subcommand;
import top.polar.api.user.User;

/** {@code /polar logs} below Polar's own command, which only hands over the words. */
final class PolarSubcommandLogs extends Subcommand {

    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final Messages messages;

    PolarSubcommandLogs(LiteralCommandNode<CommandSourceStack> logs, Messages messages) {
        super(logs.getName(), false, "rooklogs.polar");
        this.messages = messages;
        dispatcher.getRoot().addChild(logs);
    }

    @Override
    public void execute(@Nullable User user, String label, String[] words) {
        CommandSender sender = sender(user);
        if (sender == null) {
            return;
        }
        try {
            dispatcher.execute(typed(words), new PolarSource(sender));
        } catch (CommandSyntaxException _) {
            sender.sendMessage(messages.get("error.polar-usage"));
        }
    }

    @Override
    public List<String> onTabComplete(@Nullable User user, String[] words) {
        CommandSender sender = sender(user);
        if (sender == null) {
            return List.of();
        }
        return dispatcher.getCompletionSuggestions(dispatcher.parse(typed(words), new PolarSource(sender)))
                .join().getList().stream().map(Suggestion::getText).toList();
    }

    // the console has no user, and Polar may still hold the player of before a reconfiguration, who has no permissions
    private static @Nullable CommandSender sender(@Nullable User user) {
        return user == null ? Bukkit.getConsoleSender() : Bukkit.getPlayer(user.uuid());
    }

    private String typed(String[] words) {
        return label() + " " + String.join(" ", words);
    }
}
