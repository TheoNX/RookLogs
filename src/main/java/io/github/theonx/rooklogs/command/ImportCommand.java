package io.github.theonx.rooklogs.command;

import static io.github.theonx.rooklogs.message.Messages.value;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.github.theonx.rooklogs.message.Messages;
import io.github.theonx.rooklogs.polar.PolarLogsImport;
import net.kyori.adventure.audience.Audience;
import org.slf4j.Logger;

/** Copies the history of another plugin. */
public final class ImportCommand {

    private static final String PERMISSION = "rooklogs.import";

    private final PolarLogsImport polarLogs;
    private final Messages messages;
    private final Logger logger;

    public ImportCommand(PolarLogsImport polarLogs, Messages messages, Logger logger) {
        this.polarLogs = polarLogs;
        this.messages = messages;
        this.logger = logger;
    }

    LiteralArgumentBuilder<CommandSourceStack> builder() {
        return Commands.literal("import")
                .requires(ImportCommand::isAllowed)
                .then(Commands.literal("polarlogs").executes(this::start));
    }

    static boolean isAllowed(CommandSourceStack source) {
        return source.getSender().hasPermission(PERMISSION);
    }

    private int start(CommandContext<CommandSourceStack> context) {
        Audience sender = context.getSource().getSender();
        if (!polarLogs.start(new Reports(sender))) {
            sender.sendMessage(messages.get("import.busy"));
            return 0;
        }
        return Command.SINGLE_SUCCESS;
    }

    private final class Reports implements PolarLogsImport.Listener {

        private final Audience sender;

        private Reports(Audience sender) {
            this.sender = sender;
        }

        @Override
        public void started() {
            sender.sendMessage(messages.get("import.started"));
        }

        @Override
        public void progress(long done, long total) {
            sender.sendMessage(messages.get("import.progress", value("done", done), value("total", total)));
        }

        @Override
        public void finished(long imported, long total) {
            logger.info("Imported {} of {} entries of PolarLogs", imported, total);
            sender.sendMessage(messages.get("import.done", value("imported", imported), value("total", total)));
        }

        @Override
        public void failed(String reason) {
            logger.error("Failed to import from PolarLogs: {}", reason);
            sender.sendMessage(messages.get("import.failed", value("reason", reason)));
        }
    }
}
