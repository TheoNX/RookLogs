package io.github.theonx.rooklogs.message;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

public final class MessageFile {

    private static final String NAME = "messages.yml";

    private MessageFile() {}

    /** A mistake in the texts never stops RookLogs, the defaults are used instead. */
    public static Messages read(Path folder, Consumer<String> error) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(create(folder.resolve(NAME)).toFile());
        } catch (IOException | InvalidConfigurationException damaged) {
            error.accept("Failed to read messages.yml, using the default: " + damaged.getMessage());
        }
        Messages messages = new Messages(yaml, defaults());
        messages.replaceInvalid(error);
        return messages;
    }

    private static Path create(Path file) throws IOException {
        if (Files.notExists(file)) {
            try (InputStream shipped = shipped()) {
                Files.createDirectories(file.getParent());
                Files.copy(shipped, file);
            }
        }
        return file;
    }

    private static YamlConfiguration defaults() {
        YamlConfiguration defaults = new YamlConfiguration();
        try (InputStreamReader reader = new InputStreamReader(shipped(), StandardCharsets.UTF_8)) {
            defaults.load(reader);
        } catch (IOException | InvalidConfigurationException damaged) {
            throw new IllegalStateException("The jar is damaged", damaged);
        }
        return defaults;
    }

    private static InputStream shipped() {
        InputStream shipped = MessageFile.class.getResourceAsStream("/" + NAME);
        if (shipped == null) {
            throw new IllegalStateException("The jar has no " + NAME);
        }
        return shipped;
    }
}
