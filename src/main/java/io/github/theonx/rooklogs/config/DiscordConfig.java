package io.github.theonx.rooklogs.config;

import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.YamlConfiguration;

public record DiscordConfig(Map<PostKind, PostConfig> posts, Set<Punishment.Kind> punishments, boolean otherPlugins) {

    private static final String KEY = "discord";
    private static final String TYPES = "types";
    private static final List<String> DEFAULT_TYPES = List.of("ban", "kick", "mute", "warning", "other");

    static DiscordConfig read(YamlConfiguration yaml) throws InvalidConfigException {
        Section punishments = Section.of(yaml, KEY + ".punishments");
        return new DiscordConfig(
                Map.of(
                        PostKind.PUNISHMENTS, PostConfig.read(punishments),
                        PostKind.ALERTS, PostConfig.read(Section.of(yaml, KEY + ".alerts")),
                        PostKind.RECORDINGS, PostConfig.read(Section.of(yaml, KEY + ".recordings"))),
                types(punishments),
                punishments.isOn("other-plugins"));
    }

    public PostConfig post(PostKind kind) {
        return posts.get(kind);
    }

    /** Every webhook, also of a kind that is off just now. */
    public Set<WebhookAddress> webhooks() {
        return posts.values().stream().flatMap(post -> post.webhook().stream()).collect(Collectors.toSet());
    }

    public boolean includes(Punishment punishment) {
        boolean isOfOtherPlugin = punishment.side() == Side.ROOK
                && punishment.check() == null
                && punishment.kind() != Punishment.Kind.DISCONNECT;
        return punishments.contains(punishment.kind()) && (otherPlugins || !isOfOtherPlugin);
    }

    private static Set<Punishment.Kind> types(Section section) throws InvalidConfigException {
        Set<Punishment.Kind> types = EnumSet.noneOf(Punishment.Kind.class);
        for (String type : section.list(TYPES, DEFAULT_TYPES)) {
            try {
                types.add(Punishment.Kind.valueOf(type.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException _) {
                throw section.invalid(TYPES, "has \"" + type
                        + "\", only ban, kick, mute, warning, disconnect and other are allowed");
            }
        }
        return Set.copyOf(types);
    }
}
