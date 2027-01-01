package io.github.theonx.rooklogs.command;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.database.DatabaseState;
import io.github.theonx.rooklogs.database.read.EntryReader;
import io.github.theonx.rooklogs.entry.Side;
import java.sql.SQLException;
import java.util.concurrent.TimeUnit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Whether the database has an entry of Polar, which another server may store at any time. */
final class StoredPolar {

    private static final int SECONDS = 30;

    private final Plugin plugin;
    private final Database database;
    private volatile boolean isThere;

    StoredPolar(Plugin plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    void watch() {
        plugin.getServer().getAsyncScheduler().runAtFixedRate(plugin, this::look, 1, SECONDS, TimeUnit.SECONDS);
    }

    boolean isThere() {
        return isThere;
    }

    private void look(ScheduledTask task) {
        if (database.state() == DatabaseState.CONNECTING) {
            return;
        }
        try (EntryReader reader = database.openReader()) {
            isThere = reader.hasEntries(Side.POLAR);
        } catch (SQLException _) {
            // the writer says what is wrong with the database
        }
        if (isThere) {
            task.cancel();
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                player.getScheduler().run(plugin, _ -> player.updateCommands(), null);
            }
        }
    }
}
