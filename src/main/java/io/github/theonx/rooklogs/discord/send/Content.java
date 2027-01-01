package io.github.theonx.rooklogs.discord.send;

import com.google.gson.JsonArray;
import org.jspecify.annotations.Nullable;

/** What a post shows. An edit has {@code alone} as well, for when the post it was meant for is gone. */
public record Content(JsonArray components, @Nullable JsonArray alone) {

    public static Content first(JsonArray components) {
        return new Content(components, null);
    }

    JsonArray of(Message message) {
        return alone != null && message.isGone(this) ? alone : components;
    }
}
