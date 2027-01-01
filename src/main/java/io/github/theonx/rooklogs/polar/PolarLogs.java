package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;

/** What the plugin PolarLogs on this server stores, posts and takes, by its config. */
record PolarLogs(ConfigurationSection config, BooleanSupplier isConnected) {

    static final String NAME = "PolarLogs";
    static final PolarLogs NONE = new PolarLogs(new MemoryConfiguration(), () -> false);

    private static final int LONGEST_REASON = 64;
    private static final List<String> TAKES_LOGS = List.of("logs", "polarlogs");

    static PolarLogs of(PluginManager plugins) {
        Plugin plugin = plugins.getPlugin(NAME);
        return plugin != null && plugin.isEnabled() ? new PolarLogs(plugin.getConfig(), () -> isConnected(plugin))
                : NONE;
    }

    // it drops what it cannot store, and has no API to ask for that
    private static boolean isConnected(Plugin plugin) {
        try {
            Object logs = plugin.getClass().getMethod("getLogs").invoke(plugin);
            return logs != null && Boolean.TRUE.equals(logs.getClass().getMethod("isConnected").invoke(logs));
        } catch (ReflectiveOperationException _) {
            return true;
        }
    }

    boolean isStoring() {
        return config.getBoolean("logs.enabled") && isConnected.getAsBoolean();
    }

    /** Whether a reason, as Polar gave it, is short enough for its table. */
    static boolean hasRoomFor(String reason) {
        return reason.length() <= LONGEST_REASON;
    }

    boolean stores(Entry entry) {
        return isStoring()
                && switch (entry) {
                    case Flag flag -> stores(section(flag.kind()), flag.check())
                            && (flag.level() == null || flag.level() >= minLevel(flag.kind()));
                    case Punishment punishment -> punishment.check() != null
                            && stores("punishment", punishment.check());
                };
    }

    private boolean stores(String section, Check check) {
        return config.getBoolean("logs.store." + section) && isListed("logs." + section + ".log_types", check);
    }

    private boolean isListed(String list, Check check) {
        List<String> types = config.getStringList(list);
        return PolarChecks.types(check).stream().anyMatch(types::contains);
    }

    private int minLevel(Flag.Kind kind) {
        return config.getInt("logs." + section(kind) + ".min_vl", 0);
    }

    private static String section(Flag.Kind kind) {
        return switch (kind) {
            case MITIGATION -> "mitigation";
            case CLOUD -> "cloud_detection";
            case DETECTION, FLAG -> "detection";
        };
    }

    /** What it posts at least a part of. */
    Set<PostKind> posts() {
        Set<PostKind> kinds = EnumSet.noneOf(PostKind.class);
        if (posts("punishment")) {
            kinds.add(PostKind.PUNISHMENTS);
        }
        if (posts("detection")) {
            kinds.add(PostKind.ALERTS);
        }
        return kinds;
    }

    boolean posts(Entry entry) {
        return switch (entry) {
            case Flag flag -> posts(section(flag.kind()))
                    && isListed(section(flag.kind()) + ".notifications", flag.check());
            case Punishment punishment -> posts("punishment")
                    && config.getStringList("punishment.types_enabled").contains(punishment.kind().name());
        };
    }

    // the address in its default config is no real one
    private boolean posts(String section) {
        return config.getBoolean(section + ".enabled")
                && WebhookAddress.parse(config.getString(section + ".webhook_url", "").strip()).isPresent();
    }

    boolean takesLogsCommand() {
        return TAKES_LOGS.contains(config.getString("command", ""));
    }
}
