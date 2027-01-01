package io.github.theonx.rooklogs.polar;

import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.github.theonx.rooklogs.config.PolarStore;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.message.Messages;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Everything RookLogs has to do with Polar, also where it is not installed. */
public final class Polar implements AutoCloseable {

    public enum State {
        NOT_INSTALLED,
        WAITING,
        FAILED,
        OFF,
        STORED,
        STORED_BY_POLARLOGS
    }

    private static final String LOADER = "PolarLoader";

    private final Plugin plugin;
    private final PolarPunishments punishments = new PolarPunishments();
    private final CompletableFuture<Void> loaded = new CompletableFuture<>();
    private volatile State connection;
    private volatile @Nullable PolarOutput output;
    private volatile Runnable stop = () -> {};

    /** Has to be made before Polar starts, as it calls back only once. */
    public Polar(Plugin plugin) {
        this.plugin = plugin;
        if (plugin.getServer().getPluginManager().getPlugin(LOADER) == null) {
            connection = State.NOT_INSTALLED;
            return;
        }
        connection = State.WAITING;
        try {
            PolarHook.whenLoaded(() -> loaded.complete(null));
        } catch (LinkageError | RuntimeException unfit) {
            failed(unfit);
        }
    }

    public boolean isInstalled() {
        return connection != State.NOT_INSTALLED;
    }

    /** Why Polar's entries are stored or not. */
    public State state() {
        PolarOutput entries = output;
        return connection == State.STORED && entries != null ? entries.state() : connection;
    }

    public PolarPunishments punishments() {
        return punishments;
    }

    public void start(
            PolarStore store,
            Database database,
            Discord discord,
            Predicate<UUID> isRecorded,
            LiteralCommandNode<CommandSourceStack> logs,
            Messages messages) {
        PolarOutput entries = new PolarOutput(database, discord, isRecorded, punishments);
        output = entries;
        change(store);
        loaded.thenRun(() -> connect(entries, logs, messages));
    }

    /** Also looks again what PolarLogs does. */
    public void change(PolarStore store) {
        PolarOutput entries = output;
        if (entries != null) {
            entries.change(store, PolarLogs.of(plugin.getServer().getPluginManager()));
        }
    }

    private void connect(PolarOutput entries, LiteralCommandNode<CommandSourceStack> logs, Messages messages) {
        try {
            PolarHook hook = PolarHook.connect(entries, this::failed);
            stop = hook::stop;
            hook.listen();
            connection = State.STORED;
            if (state() == State.STORED_BY_POLARLOGS) {
                logger().info("PolarLogs stores Polar's entries, so RookLogs only stores what it leaves out");
            }
            if (PolarLogs.of(plugin.getServer().getPluginManager()).takesLogsCommand()) {
                logger().warn("Failed to register /polar logs: PolarLogs uses it. Remove PolarLogs or change its command");
            } else {
                hook.addCommand(plugin, logs, messages);
            }
        } catch (Exception | LinkageError unfit) {
            failed(unfit);
        }
    }

    /** Players are still online while the plugins stop, so Polar goes on. */
    @Override
    public void close() {
        try {
            stop.run();
        } catch (RuntimeException | LinkageError unfit) {
            failed(unfit);
        }
    }

    private void failed(Throwable unfit) {
        if (connection != State.FAILED) {
            connection = State.FAILED;
            logger().error("Failed to use Polar's API, nothing of Polar is stored", unfit);
        }
    }

    private Logger logger() {
        return plugin.getSLF4JLogger();
    }
}
