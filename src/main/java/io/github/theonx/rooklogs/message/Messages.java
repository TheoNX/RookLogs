package io.github.theonx.rooklogs.message;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;

public final class Messages {

    private static final Map<String, TextColor> COLOURS = Map.of(
            "mark", TextColor.color(0xE0A43E),
            "name", TextColor.color(0xEBE5D9),
            "label", TextColor.color(0xEBE5D9),
            "body", TextColor.color(0xB5AA95),
            "divider", TextColor.color(0x9B9486),
            "on", TextColor.color(0x4ADE80),
            "off", TextColor.color(0xFB7185),
            "notice", TextColor.color(0xFFFF55));

    private static final Map<String, TextColor> POLAR_COLOURS = Map.of(
            "mark", TextColor.color(0x6EA2E2),
            "name", TextColor.color(0xB7CFED),
            "label", TextColor.color(0xFFFFFF),
            "body", TextColor.color(0xA9B8CC),
            "divider", TextColor.color(0x8B98AB),
            "on", TextColor.color(0x4ADE80),
            "off", TextColor.color(0xFB7185),
            "notice", TextColor.color(0xFFFF55));

    private static final class Texts {

        private final ConfigurationSection defaults;
        private volatile ConfigurationSection file;
        private volatile Set<String> replaced = new HashSet<>();

        private Texts(ConfigurationSection file, ConfigurationSection defaults) {
            this.file = file;
            this.defaults = defaults;
        }
    }

    private final Texts texts;
    private final String prefix;
    private final MiniMessage miniMessage;

    public Messages(ConfigurationSection file, ConfigurationSection defaults) {
        this(new Texts(file, defaults), "prefix", COLOURS);
    }

    private Messages(Texts texts, String prefix, Map<String, TextColor> colours) {
        this.texts = texts;
        this.prefix = prefix;
        this.miniMessage = MiniMessage.builder()
                .editTags(tags -> tags.resolvers(colours.entrySet().stream()
                        .map(colour -> Placeholder.styling(colour.getKey(), colour.getValue()))
                        .collect(Collectors.toList())))
                .build();
    }

    /** The same texts in Polar's colours. */
    public Messages ofPolar() {
        return new Messages(texts, "polar-prefix", POLAR_COLOURS);
    }

    public void changeTo(Messages newer) {
        texts.file = newer.texts.file;
        texts.replaced = newer.texts.replaced;
    }

    public Component get(String key, TagResolver... placeholders) {
        return miniMessage.deserialize(
                text(key),
                TagResolver.resolver(placeholders),
                Placeholder.component("prefix", miniMessage.deserialize(text(prefix))));
    }

    private String text(String key) {
        String text = texts.replaced.contains(key) ? null : texts.file.getString(key);
        return text == null ? Objects.requireNonNull(texts.defaults.getString(key), key) : text;
    }

    /** Uses the default of each text that is no MiniMessage, such as one with an old colour code. */
    void replaceInvalid(Consumer<String> error) {
        for (String key : texts.defaults.getKeys(true)) {
            if (!texts.defaults.isString(key)) {
                continue;
            }
            try {
                miniMessage.deserialize(text(key));
            } catch (ParsingException invalid) {
                texts.replaced.add(key);
                error.accept("Failed to read " + key + " of messages.yml, using the default: "
                        + invalid.originalText());
            }
        }
    }

    /** The key of a constant, such as {@code not-installed}. */
    public static String key(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** For anything a player, a client or an anticheat supplies, which is never read as formatting. */
    public static TagResolver value(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    public static TagResolver part(String name, Component part) {
        return Placeholder.component(name, part);
    }
}
