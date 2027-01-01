package io.github.theonx.rooklogs.config;

import java.util.List;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;

public record CommandWords(List<String> anticheat, String rook) {

    private static final String KEY = "commands";
    private static final String ROOK_KEY = "rook-command";
    private static final String DEFAULT_ROOK = "logs";
    private static final List<String> DEFAULT = List.of("anticheat", "ac");
    private static final Pattern WORD = Pattern.compile("[a-z0-9_-]{1,32}");

    static CommandWords read(YamlConfiguration yaml) throws InvalidConfigException {
        return new CommandWords(anticheat(yaml), check(ROOK_KEY, yaml.getString(ROOK_KEY, DEFAULT_ROOK)));
    }

    private static List<String> anticheat(YamlConfiguration yaml) throws InvalidConfigException {
        if (!yaml.contains(KEY)) {
            return DEFAULT;
        }
        if (!yaml.isList(KEY)) {
            throw new InvalidConfigException(KEY + " has to be a list, such as [anticheat, ac]");
        }
        List<String> words = yaml.getStringList(KEY);
        for (String word : words) {
            check(KEY, word);
        }
        return List.copyOf(words);
    }

    private static String check(String key, String word) throws InvalidConfigException {
        if (!WORD.matcher(word).matches()) {
            throw new InvalidConfigException(key + " has \"" + word + "\", only a-z, 0-9, _ and - are allowed");
        }
        return word;
    }
}
