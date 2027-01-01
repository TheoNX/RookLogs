package io.github.theonx.rooklogs.discord;

import com.google.gson.JsonArray;
import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.discord.post.Components;
import io.github.theonx.rooklogs.discord.send.Content;
import io.github.theonx.rooklogs.discord.send.Message;
import io.github.theonx.rooklogs.discord.send.Post;
import io.github.theonx.rooklogs.discord.send.Post.Importance;
import io.github.theonx.rooklogs.discord.send.Upload;
import io.github.theonx.rooklogs.discord.send.Webhooks;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** Hands posts to their webhook. Only a new one pings, since an edit cannot. */
final class Outbox {

    private final PostRules rules;
    private final Webhooks webhooks;

    Outbox(PostRules rules, Webhooks webhooks) {
        this.rules = rules;
        this.webhooks = webhooks;
    }

    void post(PostKind kind, WebhookAddress address, Message message, JsonArray components, @Nullable Upload upload) {
        List<String> roles = rules.roles(kind).stream().distinct().toList();
        Content content = Content.first(pinging(roles, components));
        send(address, new Post(importance(kind), message, content, roles, upload));
    }

    /** Adds to the post of a punishment. */
    void edit(WebhookAddress address, Message message, Content content, @Nullable Upload upload) {
        send(address, new Post(Importance.BAN, message, content, List.of(), upload));
    }

    private void send(WebhookAddress address, Post post) {
        webhooks.find(address).ifPresentOrElse(webhook -> webhook.send(post), post::dropped);
    }

    private static Importance importance(PostKind kind) {
        return switch (kind) {
            case PUNISHMENTS -> Importance.BAN;
            case RECORDINGS -> Importance.RECORDING;
            case ALERTS -> Importance.ALERT;
        };
    }

    private static JsonArray pinging(List<String> roles, JsonArray components) {
        if (roles.isEmpty()) {
            return components;
        }
        JsonArray pinging = Components.list(Components.text(
                roles.stream().map(role -> "<@&" + role + ">").collect(Collectors.joining(" "))));
        pinging.addAll(components);
        return pinging;
    }
}
