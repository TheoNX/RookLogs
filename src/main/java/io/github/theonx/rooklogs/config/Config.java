package io.github.theonx.rooklogs.config;

import java.io.IOException;
import java.nio.file.Path;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.error.MarkedYAMLException;

public record Config(
        String serverName,
        DatabaseConfig database,
        KeepConfig keep,
        CommandWords commands,
        PolarStore polar,
        DiscordConfig discord) {

    private static final String SERVER_NAME = "server-name";

    public static Config read(Path file) throws InvalidConfigException {
        YamlConfiguration yaml = load(file);
        return new Config(
                serverName(yaml),
                DatabaseConfig.read(Section.of(yaml, "database")),
                KeepConfig.read(Section.of(yaml, "keep")),
                CommandWords.read(yaml),
                PolarStore.read(Section.of(yaml, "polar")),
                DiscordConfig.read(yaml));
    }

    private static String serverName(YamlConfiguration yaml) throws InvalidConfigException {
        if (yaml.contains(SERVER_NAME) && !yaml.isString(SERVER_NAME)) {
            throw new InvalidConfigException(SERVER_NAME + " has to be a text, put it in quotes");
        }
        return yaml.getString(SERVER_NAME, "").strip();
    }

    // Bukkit's own loading falls back to the shipped values for a damaged file, which would silently switch to SQLite
    private static YamlConfiguration load(Path file) throws InvalidConfigException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException unreadable) {
            throw new InvalidConfigException(unreadable.toString());
        } catch (InvalidConfigurationException damaged) {
            throw new InvalidConfigException("it is not valid YAML" + place(damaged));
        }
        return yaml;
    }

    // the parser's own message quotes the line, which may be the one of the password
    private static String place(InvalidConfigurationException damaged) {
        if (damaged.getCause() instanceof MarkedYAMLException marked && marked.getProblemMark() != null) {
            return ", see line " + (marked.getProblemMark().getLine() + 1);
        }
        return "";
    }
}
