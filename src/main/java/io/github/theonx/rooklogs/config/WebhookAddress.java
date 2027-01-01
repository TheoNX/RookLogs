package io.github.theonx.rooklogs.config;

import java.net.URI;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The address of a Discord webhook. Whoever has the url can post, so only the id is ever shown. */
public record WebhookAddress(String url, long id, String thread) {

    private static final Pattern ADDRESS = Pattern.compile("https://(?:(?:canary|ptb)\\.)?discord(?:app)?\\.com"
            + "/api/(?:v\\d+/)?webhooks/(\\d{15,19})/([\\w-]+)/?(?:\\?thread_id=(\\d{15,19}))?");

    public static Optional<WebhookAddress> parse(String text) {
        Matcher address = ADDRESS.matcher(text);
        if (!address.matches()) {
            return Optional.empty();
        }
        String url = "https://discord.com/api/v10/webhooks/" + address.group(1) + "/" + address.group(2);
        String thread = address.group(3) == null ? "" : address.group(3);
        return Optional.of(new WebhookAddress(url, Long.parseLong(address.group(1)), thread));
    }

    public URI posts() {
        return URI.create(url + "?wait=true&with_components=true" + inThread());
    }

    public URI message(String messageId) {
        return URI.create(url + "/messages/" + messageId + "?with_components=true" + inThread());
    }

    private String inThread() {
        return thread.isEmpty() ? "" : "&thread_id=" + thread;
    }

    @Override
    public String toString() {
        return "Discord webhook " + id;
    }
}
