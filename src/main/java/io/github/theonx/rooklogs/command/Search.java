package io.github.theonx.rooklogs.command;

import static io.github.theonx.rooklogs.message.Messages.value;

import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.database.DatabaseState;
import io.github.theonx.rooklogs.database.read.EntryReader;
import io.github.theonx.rooklogs.database.read.StoredPlayer;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.list.EntryList;
import io.github.theonx.rooklogs.message.Messages;
import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Semaphore;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.slf4j.Logger;

/** Runs a search away from the server's threads, and sends what it found. */
public final class Search {

    @FunctionalInterface
    interface Query {
        Component run(EntryList list, StoredPlayer player) throws SQLException;
    }

    private static final int MAX_AT_ONCE = 4;

    private final Database database;
    private final Logger logger;
    private final Semaphore running = new Semaphore(MAX_AT_ONCE);

    public Search(Database database, Logger logger) {
        this.database = database;
        this.logger = logger;
    }

    void start(Audience sender, Messages messages, String player, Set<Side> visible, Query query) {
        if (database.state() == DatabaseState.CONNECTING) {
            sender.sendMessage(messages.get("error.not-connected"));
            return;
        }
        if (!running.tryAcquire()) {
            sender.sendMessage(messages.get("error.busy"));
            return;
        }
        Thread.ofVirtual().name("RookLogs search").start(() -> {
            try {
                sender.sendMessage(find(messages, player, visible, query));
            } finally {
                running.release();
            }
        });
    }

    private Component find(Messages messages, String name, Set<Side> visible, Query query) {
        try (EntryReader reader = database.openReader()) {
            EntryList list = new EntryList(reader);
            Optional<StoredPlayer> player = list.player(name, visible);
            return player.isPresent()
                    ? query.run(list, player.get())
                    : messages.get("error.unknown-player", value("player", name));
        } catch (SQLException | RuntimeException failure) {
            logger.error("Failed to search the entries of {}", name, failure);
            return messages.get("error.failed");
        }
    }
}
