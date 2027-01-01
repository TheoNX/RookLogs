package io.github.theonx.rooklogs.command;

import static io.github.theonx.rooklogs.message.Messages.part;
import static io.github.theonx.rooklogs.message.Messages.value;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.database.WebhookLimits.Limit;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.discord.send.Webhook;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.list.Format;
import io.github.theonx.rooklogs.message.Messages;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

/** What is posted to Discord, and how large a file each webhook takes. */
public final class WebhookCommands {

    private static final String PERMISSION = "rooklogs.webhook";
    private static final long MIB = 1024 * 1024;

    private final Discord discord;
    private final Messages messages;

    public WebhookCommands(Discord discord, Messages messages) {
        this.discord = discord;
        this.messages = messages;
    }

    LiteralArgumentBuilder<CommandSourceStack> webhook() {
        return Commands.literal("webhook")
                .requires(WebhookCommands::isAllowed)
                .then(Commands.literal("check").executes(this::check));
    }

    static boolean isAllowed(CommandSourceStack source) {
        return source.getSender().hasPermission(PERMISSION);
    }

    /** Reads the database, so it runs away from the server's threads. */
    void showStatus(Audience sender, boolean hasPolar) {
        for (PostKind kind : PostKind.values()) {
            sender.sendMessage(messages.get(
                    "status.posts", value("kind", Format.name(kind)), part("state", state(discord.state(kind, Side.ROOK)))));
            Discord.State ofPolar = discord.state(kind, Side.POLAR);
            if (hasPolar && ofPolar == Discord.State.POSTED_BY_POLARLOGS) {
                sender.sendMessage(messages.get(
                        "status.posts-of-polar", value("kind", Format.name(kind)), part("state", state(ofPolar))));
            }
        }
        Thread.ofVirtual().name("RookLogs status").start(() -> discord.webhooks().forEach((address, webhook) ->
                sender.sendMessage(limit(address.id(), webhook.uploadLimit()))));
    }

    private Component state(Discord.State state) {
        return messages.get("status.posts-" + Messages.key(state));
    }

    private Component limit(long webhook, Optional<Limit> limit) {
        return limit.map(known -> messages.get(
                        "status.limit",
                        value("webhook", webhook),
                        value("size", known.bytes() / MIB),
                        value("time", Format.ago(known.learnedAt(), System.currentTimeMillis()))))
                .orElseGet(() -> messages.get("status.no-limit", value("webhook", webhook)));
    }

    private int check(CommandContext<CommandSourceStack> context) {
        Audience sender = context.getSource().getSender();
        Map<Long, Webhook> webhooks = discord.webhooks().entrySet().stream()
                .collect(Collectors.toMap(entry -> entry.getKey().id(), Map.Entry::getValue, (first, _) -> first));
        if (webhooks.isEmpty()) {
            sender.sendMessage(messages.get("webhook.none"));
            return 0;
        }
        webhooks.forEach((id, webhook) -> {
            boolean hasStarted = webhook.check(limit -> sender.sendMessage(limit.isPresent()
                    ? limit(id, limit)
                    : messages.get("webhook.failed", value("webhook", id))));
            sender.sendMessage(messages.get(hasStarted ? "webhook.checking" : "webhook.busy", value("webhook", id)));
        });
        return Command.SINGLE_SUCCESS;
    }
}
