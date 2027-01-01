package io.github.theonx.rooklogs.rook;

import ac.rook.api.Rook;
import ac.rook.api.RookApi;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.discord.RookPosts;
import io.github.theonx.rooklogs.polar.PolarPunishments;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.nio.file.Path;
import java.util.UUID;
import org.bukkit.plugin.java.JavaPlugin;

/** Connects to Rook. This class and those it uses are only loaded where Rook is installed. */
final class RookHook {

    private final JavaPlugin plugin;
    private final RookApi api;
    private final RecordedPlayers recorded;
    private final RookWebhooks webhooks;

    RookHook(JavaPlugin plugin, Path rookFolder) {
        this.plugin = plugin;
        this.api = Rook.get();
        this.recorded = new RecordedPlayers(api);
        this.webhooks = new RookWebhooks(rookFolder, System::getenv);
    }

    String serverName() {
        return api.serverName();
    }

    RookPosts posts() {
        return webhooks.read();
    }

    boolean isRecorded(UUID player) {
        return recorded.contains(player);
    }

    void addCommand(LiteralCommandNode<CommandSourceStack> logs) {
        try {
            api.subcommands().register(plugin, logs, "Lists what Rook flagged and punished");
        } catch (IllegalArgumentException taken) {
            plugin.getSLF4JLogger().warn("Failed to register /rook {}: {}", logs.getName(), taken.getMessage());
        }
    }

    void listen(PolarPunishments polarPunishments, Database database, Discord discord) {
        new RookEventListener(plugin, api, recorded, polarPunishments, webhooks, database, discord).register();
    }
}
