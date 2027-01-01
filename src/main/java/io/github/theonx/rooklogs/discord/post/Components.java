package io.github.theonx.rooklogs.discord.post;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.UUID;

/** The parts a Discord message is made of. */
public final class Components {

    static final int RED = 0xFB7185;
    static final int GOLD = 0xE0A43E;

    private static final String HEAD = "https://mc-heads.net/avatar/%s/64";

    private Components() {}

    public static JsonArray list(JsonElement... components) {
        JsonArray list = new JsonArray();
        List.of(components).forEach(list::add);
        return list;
    }

    public static JsonObject text(String markdown) {
        JsonObject text = component(10);
        text.addProperty("content", markdown);
        return text;
    }

    public static JsonObject file(String name) {
        JsonObject file = component(13);
        file.add("file", url("attachment://" + name));
        return file;
    }

    static JsonObject separator() {
        return component(14);
    }

    static JsonObject withHead(UUID player, String markdown) {
        JsonObject head = component(11);
        head.add("media", url(HEAD.formatted(player)));
        JsonObject section = component(9);
        section.add("components", list(text(markdown)));
        section.add("accessory", head);
        return section;
    }

    static JsonObject box(int colour, List<JsonObject> parts) {
        JsonObject box = component(17);
        box.addProperty("accent_color", colour);
        box.add("components", list(parts.toArray(JsonElement[]::new)));
        return box;
    }

    private static JsonObject component(int type) {
        JsonObject component = new JsonObject();
        component.addProperty("type", type);
        return component;
    }

    private static JsonObject url(String url) {
        JsonObject media = new JsonObject();
        media.addProperty("url", url);
        return media;
    }
}
