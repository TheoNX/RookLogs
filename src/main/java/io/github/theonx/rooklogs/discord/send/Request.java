package io.github.theonx.rooklogs.discord.send;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.theonx.rooklogs.config.WebhookAddress;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One request to Discord. {@link #route()} is what Discord counts its limits by. */
record Request(String route, URI uri, @Nullable JsonObject json, @Nullable Attachment file) {

    private static final int COMPONENTS = 1 << 15;
    private static final Duration ANSWER_TIME = Duration.ofSeconds(30);
    private static final long SLOWEST_BYTES_PER_SECOND = 256 * 1024;

    static Request post(WebhookAddress webhook, JsonArray components, Collection<String> roles) {
        return new Request("POST", webhook.posts(), message(components, roles), null);
    }

    static Request edit(WebhookAddress webhook, String messageId, JsonArray components) {
        return new Request("PATCH", webhook.message(messageId), message(components, List.of()), null);
    }

    static Request delete(WebhookAddress webhook, String messageId) {
        return new Request("DELETE", webhook.message(messageId), null, null);
    }

    boolean isNewPost() {
        return route.equals("POST");
    }

    Request with(Attachment attachment) {
        JsonObject described = new JsonObject();
        described.addProperty("id", 0);
        described.addProperty("filename", attachment.name());
        JsonArray attachments = new JsonArray();
        attachments.add(described);
        JsonObject withFile = json == null ? new JsonObject() : json.deepCopy();
        withFile.add("attachments", attachments);
        return new Request(route, uri, withFile, attachment);
    }

    HttpRequest http(String userAgent) {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).header("User-Agent", userAgent).timeout(timeout());
        if (json == null) {
            return request.method(route, BodyPublishers.noBody()).build();
        }
        if (file == null) {
            return request.header("Content-Type", "application/json")
                    .method(route, BodyPublishers.ofString(json.toString()))
                    .build();
        }
        String boundary = UUID.randomUUID().toString();
        return request.header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .method(route, multipart(boundary, json, file))
                .build();
    }

    private Duration timeout() {
        return file == null ? ANSWER_TIME : ANSWER_TIME.plusSeconds(file.bytes() / SLOWEST_BYTES_PER_SECOND);
    }

    // only the roles of the config can be pinged, never what a player's name or client says
    private static JsonObject message(JsonArray components, Collection<String> roles) {
        JsonArray pinged = new JsonArray();
        roles.forEach(pinged::add);
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new JsonArray());
        mentions.add("roles", pinged);
        JsonObject message = new JsonObject();
        message.addProperty("flags", COMPONENTS);
        message.add("allowed_mentions", mentions);
        message.add("components", components);
        return message;
    }

    private static BodyPublisher multipart(String boundary, JsonObject json, Attachment file) {
        String start = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"payload_json\"\r\n"
                + "Content-Type: application/json\r\n\r\n" + json
                + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\""
                + file.name() + "\"\r\nContent-Type: application/octet-stream\r\n\r\n";
        return BodyPublishers.concat(
                BodyPublishers.ofString(start),
                file.content(),
                BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"));
    }
}
