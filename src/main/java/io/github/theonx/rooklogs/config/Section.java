package io.github.theonx.rooklogs.config;

import java.util.List;
import java.util.Locale;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** A section of config.yml that refuses a value of the wrong type, where Bukkit would silently use the default. */
record Section(String name, ConfigurationSection yaml) {

    static Section of(YamlConfiguration yaml, String name) throws InvalidConfigException {
        for (int end = name.indexOf('.'); end >= 0; end = name.indexOf('.', end + 1)) {
            refuseValue(yaml, name.substring(0, end));
        }
        refuseValue(yaml, name);
        ConfigurationSection section = yaml.getConfigurationSection(name);
        return new Section(name, section == null ? yaml.createSection(name) : section);
    }

    private static void refuseValue(YamlConfiguration yaml, String name) throws InvalidConfigException {
        if (yaml.get(name) != null && !yaml.isConfigurationSection(name)) {
            throw new InvalidConfigException(name + " has no value of its own, its settings are below it");
        }
    }

    // YAML reads an unquoted 0123 as another number. The value may be the password, so it is not shown
    String text(String key) throws InvalidConfigException {
        if (yaml.contains(key) && !yaml.isString(key)) {
            throw invalid(key, "has to be a text, put it in quotes");
        }
        return yaml.getString(key, "");
    }

    String requiredText(String key) throws InvalidConfigException {
        String text = text(key).strip();
        if (text.isEmpty()) {
            throw invalid(key, "is empty");
        }
        return text;
    }

    int number(String key, int fallback, int max) throws InvalidConfigException {
        if (yaml.contains(key) && !yaml.isInt(key)) {
            throw invalid(key, "is \"" + yaml.get(key) + "\", it has to be a number without quotes");
        }
        int number = yaml.getInt(key, fallback);
        if (number < 0 || number > max) {
            throw invalid(key, "is " + number + ", it has to be from 0 to " + max);
        }
        return number;
    }

    boolean isOn(String key) throws InvalidConfigException {
        if (yaml.contains(key) && !yaml.isBoolean(key)) {
            throw invalid(key, "is \"" + yaml.get(key) + "\", it has to be true or false without quotes");
        }
        return yaml.getBoolean(key, false);
    }

    String word(String key, String fallback) {
        return String.valueOf(yaml.get(key, fallback)).toLowerCase(Locale.ROOT);
    }

    List<String> list(String key, List<String> fallback) throws InvalidConfigException {
        if (!yaml.contains(key)) {
            return fallback;
        }
        if (!yaml.isList(key)) {
            throw invalid(key, "has to be a list, such as []");
        }
        return List.copyOf(yaml.getStringList(key));
    }

    InvalidConfigException invalid(String key, String problem) {
        return new InvalidConfigException(name + "." + key + " " + problem);
    }
}
