package io.github.theonx.rooklogs;

import io.github.theonx.rooklogs.command.AdminCommands;
import io.github.theonx.rooklogs.command.AnticheatCommands;
import io.github.theonx.rooklogs.command.ImportCommand;
import io.github.theonx.rooklogs.command.Search;
import io.github.theonx.rooklogs.command.WebhookCommands;
import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DiscordConfig;
import io.github.theonx.rooklogs.config.InvalidConfigException;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.database.DatabaseType;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.WebhookLimits;
import io.github.theonx.rooklogs.discord.Discord;
import io.github.theonx.rooklogs.discord.RookPosts;
import io.github.theonx.rooklogs.discord.send.Webhooks;
import io.github.theonx.rooklogs.message.MessageFile;
import io.github.theonx.rooklogs.message.Messages;
import io.github.theonx.rooklogs.polar.Polar;
import io.github.theonx.rooklogs.polar.PolarLogsImport;
import io.github.theonx.rooklogs.rook.RookConnection;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

public final class RookLogs extends JavaPlugin {

    private static final Duration COMBINE_ALERTS = Duration.ofSeconds(15);
    private static final Duration DISCORD_PAUSE = Duration.ofSeconds(1);

    private @Nullable Polar polar;
    private @Nullable PolarLogsImport polarLogsImport;
    private @Nullable Database database;
    private @Nullable Discord discord;

    @Override
    public void onLoad() {
        polar = new Polar(this);
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            start(readConfig(), readMessages(), Objects.requireNonNull(polar));
        } catch (InvalidConfigException invalid) {
            getSLF4JLogger().error("Failed to read config.yml: {}", invalid.getMessage());
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void start(Config config, Messages messages, Polar polar) {
        RookConnection rook = new RookConnection(this);
        Supplier<String> serverName = config.serverName().isEmpty() ? rook::serverName : config::serverName;
        warn(config, serverName.get(), rook.isInstalled() || polar.isInstalled());
        Log log = new Log(getSLF4JLogger()::info, getSLF4JLogger()::error);
        Database entries = new Database(config, getDataPath().resolve("rooklogs.db"), serverName, log);
        database = entries;
        entries.start();

        Discord posts = openDiscord(config.discord(), rook.posts(), entries.webhookLimits(), serverName, log);
        discord = posts;
        posts.start();

        PolarLogsImport history = new PolarLogsImport(getDataPath().getParent(), entries, config.keep());
        polarLogsImport = history;
        AdminCommands admin = new AdminCommands(
                entries,
                messages,
                new WebhookCommands(posts, messages),
                new ImportCommand(history, messages, getSLF4JLogger()),
                rook,
                polar,
                () -> reload(posts, polar, messages));
        AnticheatCommands commands =
                new AnticheatCommands(this, new Search(entries, getSLF4JLogger()), messages, admin);
        commands.register(config.commands().anticheat());
        if (polar.isInstalled()) {
            polar.start(config.polar(), entries, posts, rook::isRecorded, commands.polarLogs(), messages.ofPolar());
        } else {
            commands.registerPolar(entries);
        }
        rook.start(commands.rookLogs(config.commands().rook()), polar.punishments(), entries, posts);
    }

    private void warn(Config config, String serverName, boolean hasAnticheat) {
        if (!hasAnticheat) {
            getSLF4JLogger().warn("Neither Rook nor Polar is installed, so nothing new is stored on this server");
        } else if (config.database().type() != DatabaseType.SQLITE
                && serverName.equals(RookConnection.DEFAULT_SERVER_NAME)) {
            getSLF4JLogger().warn("server-name in config.yml is not set, so entries do not say which server they are from");
        }
    }

    private Discord openDiscord(
            DiscordConfig config, RookPosts rookPosts, WebhookLimits limits, Supplier<String> server, Log log) {
        return new Discord(
                config,
                rookPosts,
                new Webhooks(limits, log, DISCORD_PAUSE),
                getDataPath().resolve("uploads"),
                server,
                COMBINE_ALERTS,
                log);
    }

    private void reload(Discord posts, Polar polar, Messages messages) throws InvalidConfigException {
        Config changed = readConfig();
        posts.reload(changed.discord());
        polar.change(changed.polar());
        messages.changeTo(readMessages());
    }

    private Config readConfig() throws InvalidConfigException {
        return Config.read(getDataPath().resolve("config.yml"));
    }

    private Messages readMessages() {
        return MessageFile.read(getDataPath(), getSLF4JLogger()::error);
    }

    @Override
    public void onDisable() {
        if (polarLogsImport != null) {
            polarLogsImport.close();
        }
        if (polar != null) {
            polar.close();
        }
        if (discord != null) {
            discord.close();
        }
        if (database != null) {
            database.close();
        }
    }
}
