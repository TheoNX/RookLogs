package io.github.theonx.rooklogs.command;

import static io.github.theonx.rooklogs.message.Messages.value;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.theonx.rooklogs.config.InvalidConfigException;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.message.Messages;
import io.github.theonx.rooklogs.polar.Polar;
import io.github.theonx.rooklogs.rook.RookConnection;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.command.CommandSender;

/** What belongs to RookLogs itself, next to a list of entries. */
public final class AdminCommands {

    @FunctionalInterface
    public interface Reload {
        void run() throws InvalidConfigException;
    }

    private static final String STATUS_PERMISSION = "rooklogs.status";
    private static final String RELOAD_PERMISSION = "rooklogs.reload";

    private final Database database;
    private final Messages messages;
    private final WebhookCommands webhooks;
    private final ImportCommand imports;
    private final RookConnection rook;
    private final Polar polar;
    private final Reload reload;

    public AdminCommands(
            Database database,
            Messages messages,
            WebhookCommands webhooks,
            ImportCommand imports,
            RookConnection rook,
            Polar polar,
            Reload reload) {
        this.database = database;
        this.messages = messages;
        this.webhooks = webhooks;
        this.imports = imports;
        this.rook = rook;
        this.polar = polar;
        this.reload = reload;
    }

    LiteralArgumentBuilder<CommandSourceStack> addTo(LiteralArgumentBuilder<CommandSourceStack> logs) {
        return logs.requires(logs.getRequirement().or(AdminCommands::isAllowed))
                .then(status())
                .then(webhooks.webhook())
                .then(imports.builder())
                .then(Commands.literal("reload").requires(AdminCommands::mayReload).executes(this::reload));
    }

    private LiteralArgumentBuilder<CommandSourceStack> status() {
        return Commands.literal("status")
                .requires(AdminCommands::maySeeStatus)
                .executes(this::showStatus);
    }

    private static boolean isAllowed(CommandSourceStack source) {
        return maySeeStatus(source)
                || mayReload(source)
                || WebhookCommands.isAllowed(source)
                || ImportCommand.isAllowed(source);
    }

    private static boolean maySeeStatus(CommandSourceStack source) {
        return source.getSender().hasPermission(STATUS_PERMISSION);
    }

    private static boolean mayReload(CommandSourceStack source) {
        return source.getSender().hasPermission(RELOAD_PERMISSION);
    }

    private int reload(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        try {
            reload.run();
        } catch (InvalidConfigException invalid) {
            sender.sendMessage(messages.get("reload.failed", value("reason", invalid.getMessage())));
            return 0;
        }
        sender.sendMessage(messages.get("reload.done"));
        return Command.SINGLE_SUCCESS;
    }

    private int showStatus(CommandContext<CommandSourceStack> context) {
        String key = switch (database.state()) {
            case CONNECTING -> "status.connecting";
            case READY -> "status.ready";
            case TOO_OLD -> "status.too-old";
            case CLOSED -> "status.closed";
        };
        context.getSource().getSender().sendMessage(messages.get(
                "status.database",
                Messages.part("state", messages.get(key)),
                value("place", database.place()),
                value("waiting", database.waiting()),
                value("dropped", database.dropped())));
        if (rook.isInstalled()) {
            context.getSource().getSender().sendMessage(messages.get(
                    "status.rook", Messages.part("state", messages.get("status.rook-" + Messages.key(rook.state())))));
        }
        if (polar.isInstalled()) {
            context.getSource().getSender().sendMessage(messages.get(
                    "status.polar", Messages.part("state", messages.get("status.polar-" + Messages.key(polar.state())))));
        }
        webhooks.showStatus(context.getSource().getSender(), polar.isInstalled());
        return Command.SINGLE_SUCCESS;
    }
}
