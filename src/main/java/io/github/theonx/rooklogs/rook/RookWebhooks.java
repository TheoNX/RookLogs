package io.github.theonx.rooklogs.rook;

import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.discord.RookPosts;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;

/** Reads from Rook's own files what it posts to Discord, as its API does not tell. */
final class RookWebhooks {

    private static final Map<PostKind, String> SECTIONS = Map.of(
            PostKind.PUNISHMENTS, "punishments",
            PostKind.ALERTS, "flags",
            PostKind.RECORDINGS, "recordings");
    // Rook reports any other address and posts nothing to it
    private static final Pattern ADDRESS = Pattern.compile(
            "(?i)https://(?:(?:canary|ptb)\\.)?discord(?:app)?\\.com(?::443)?/api(?:/v\\d+)?/webhooks/\\d{1,20}/[\\w-]+/?(?:\\?.*)?");
    private static final Pattern VARIABLE = Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)}");

    private final Path folder;
    private final UnaryOperator<@Nullable String> environment;

    RookWebhooks(Path folder, UnaryOperator<@Nullable String> environment) {
        this.folder = folder;
        this.environment = environment;
    }

    RookPosts read() {
        ConfigurationSection webhooks = file("webhooks.yml");
        Set<PostKind> kinds = EnumSet.noneOf(PostKind.class);
        SECTIONS.forEach((kind, section) -> {
            String webhook = webhooks.getString(section + ".webhook", "");
            if (ADDRESS.matcher(webhooks.getString("webhooks." + webhook + ".url", "").strip()).matches()) {
                kinds.add(kind);
            }
        });
        boolean isLocal = filled(file("storage.yml").getString("type", "local")).equalsIgnoreCase("local");
        return new RookPosts(
                Set.copyOf(kinds), isLocal && webhooks.getBoolean("recordings.delete-after-sending", true));
    }

    private String filled(String text) {
        return VARIABLE.matcher(text).replaceAll(variable -> {
            String value = environment.apply(variable.group(1));
            return Matcher.quoteReplacement(value == null ? variable.group() : value);
        });
    }

    // Rook says what is wrong with a damaged file. The error is not logged, as it quotes the line, which may be a secret
    private ConfigurationSection file(String name) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(folder.resolve(name).toFile());
        } catch (IOException | InvalidConfigurationException _) {
            return new YamlConfiguration();
        }
        return yaml;
    }
}
