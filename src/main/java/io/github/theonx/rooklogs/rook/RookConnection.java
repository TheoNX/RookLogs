package io.github.theonx.rooklogs.rook;

import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.discord.RookPosts;
import io.github.theonx.rooklogs.polar.PolarPunishments;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.UUID;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/** Everything RookLogs has to do with Rook, also where it is not installed. */
public final class RookConnection {

    public enum State {
        NOT_INSTALLED,
        FAILED,
        STORED
    }

    /** What Rook is called by default as well. */
    public static final String DEFAULT_SERVER_NAME = "server";

    private static final String NAME = "Rook";

    private final JavaPlugin plugin;
    private final @Nullable RookHook hook;
    private volatile State state;

    public RookConnection(JavaPlugin plugin) {
        this.plugin = plugin;
        Plugin rook = plugin.getServer().getPluginManager().getPlugin(NAME);
        state = rook == null ? State.NOT_INSTALLED : State.STORED;
        hook = rook == null ? null : connect(rook);
    }

    private @Nullable RookHook connect(Plugin rook) {
        if (!rook.isEnabled()) {
            state = State.FAILED;
            plugin.getSLF4JLogger().error("Rook did not start, so nothing of it is stored");
            return null;
        }
        try {
            return new RookHook(plugin, plugin.getDataPath().resolveSibling(NAME));
        } catch (RuntimeException | LinkageError unfit) {
            failed(unfit);
            return null;
        }
    }

    public boolean isInstalled() {
        return state != State.NOT_INSTALLED;
    }

    public State state() {
        return state;
    }

    public String serverName() {
        return hook == null ? DEFAULT_SERVER_NAME : hook.serverName();
    }

    public RookPosts posts() {
        return hook == null ? RookPosts.NONE : hook.posts();
    }

    public boolean isRecorded(UUID player) {
        return hook != null && hook.isRecorded(player);
    }

    public void start(
            LiteralCommandNode<CommandSourceStack> logs,
            PolarPunishments polarPunishments,
            Database database,
            Discord discord) {
        if (hook == null) {
            return;
        }
        try {
            hook.addCommand(logs);
            hook.listen(polarPunishments, database, discord);
        } catch (RuntimeException | LinkageError unfit) {
            failed(unfit);
        }
    }

    private void failed(Throwable unfit) {
        state = State.FAILED;
        plugin.getSLF4JLogger().error("Failed to use Rook's API, so entries of Rook are missing", unfit);
    }
}
