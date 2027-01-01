package io.github.theonx.rooklogs.config;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** One kind of post. Without a webhook it is off. */
public record PostConfig(Mode mode, Optional<WebhookAddress> webhook, List<String> roles) {

    public enum Mode {
        /** Only while the anticheat does not post it itself. */
        AUTO,
        ON,
        OFF
    }

    private static final Pattern ROLE = Pattern.compile("\\d{15,20}");

    static PostConfig read(Section section) throws InvalidConfigException {
        return new PostConfig(mode(section), webhook(section), roles(section));
    }

    private static Mode mode(Section section) throws InvalidConfigException {
        String mode = section.word("post", "auto");
        return switch (mode) {
            case "auto" -> Mode.AUTO;
            // YAML reads an unquoted on and off as true and false
            case "on", "true" -> Mode.ON;
            case "off", "false" -> Mode.OFF;
            default -> throw section.invalid("post", "is \"" + mode + "\", it has to be auto, on or off");
        };
    }

    // the address is as secret as a password, so a wrong one is not shown
    private static Optional<WebhookAddress> webhook(Section section) throws InvalidConfigException {
        String text = section.text("webhook").strip();
        Optional<WebhookAddress> address = WebhookAddress.parse(text);
        if (!text.isEmpty() && address.isEmpty()) {
            throw section.invalid("webhook", "is not the address of a Discord webhook");
        }
        return address;
    }

    private static List<String> roles(Section section) throws InvalidConfigException {
        List<String> roles = section.list("ping", List.of());
        for (String role : roles) {
            if (!ROLE.matcher(role).matches()) {
                throw section.invalid("ping", "has \"" + role + "\", it has to be the id of a role");
            }
        }
        return roles;
    }
}
