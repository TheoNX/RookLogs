package io.github.theonx.rooklogs.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.message.Messages;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.bukkit.plugin.java.JavaPlugin;

public final class AnticheatCommands {

    private static final int AFTER_OTHER_PLUGINS = 1_000;
    private static final String POLAR = "polar";
    private static final String LOGS = "logs";

    private final JavaPlugin plugin;
    private final Search search;
    private final Messages messages;
    private final AdminCommands admin;

    public AnticheatCommands(JavaPlugin plugin, Search search, Messages messages, AdminCommands admin) {
        this.plugin = plugin;
        this.search = search;
        this.messages = messages;
        this.admin = admin;
    }

    public void register(List<String> words) {
        whenRegistering(commands -> words.forEach(word -> register(commands, word, allLogs(word), () -> true)));
    }

    /** For a server without Polar, which can still see what others in the network stored. */
    public void registerPolar(Database database) {
        StoredPolar stored = new StoredPolar(plugin, database);
        stored.watch();
        whenRegistering(commands -> register(commands, POLAR, polarLogs(), stored::isThere));
    }

    LiteralCommandNode<CommandSourceStack> allLogs(String word) {
        return admin.addTo(logs(messages, word, LOGS, EnumSet.allOf(Side.class))).build();
    }

    public LiteralCommandNode<CommandSourceStack> rookLogs(String word) {
        return admin.addTo(logs(messages, "rook", word, EnumSet.of(Side.ROOK))).build();
    }

    public LiteralCommandNode<CommandSourceStack> polarLogs() {
        return logs(messages.ofPolar(), POLAR, LOGS, EnumSet.of(Side.POLAR)).build();
    }

    private LiteralArgumentBuilder<CommandSourceStack> logs(
            Messages look, String parent, String word, Set<Side> sides) {
        return new LogsCommand(search, look, parent, word, sides).builder();
    }

    private void whenRegistering(Consumer<Commands> registration) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS
                .newHandler(event -> registration.accept(event.registrar()))
                .priority(AFTER_OTHER_PLUGINS));
    }

    private void register(
            Commands commands, String word, LiteralCommandNode<CommandSourceStack> logs, BooleanSupplier isShown) {
        if (commands.getDispatcher().getRoot().getChild(word) != null) {
            plugin.getSLF4JLogger().warn("Failed to register /{}: another plugin uses it", word);
            return;
        }
        commands.register(
                Commands.literal(word)
                        .requires(source -> isShown.getAsBoolean() && logs.canUse(source))
                        .then(logs)
                        .build(),
                "Lists what the anticheats flagged and punished");
    }
}
