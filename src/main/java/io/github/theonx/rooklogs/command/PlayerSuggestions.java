package io.github.theonx.rooklogs.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class PlayerSuggestions {

    private PlayerSuggestions() {}

    static CompletableFuture<Suggestions> suggest(
            CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        CommandSender sender = context.getSource().getSender();
        for (Player player : sender.getServer().getOnlinePlayers()) {
            String name = StringArgumentType.escapeIfRequired(player.getName());
            boolean isVisible = !(sender instanceof Player viewer) || viewer.canSee(player);
            if (isVisible && name.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }
}
