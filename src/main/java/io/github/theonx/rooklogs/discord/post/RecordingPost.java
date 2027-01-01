package io.github.theonx.rooklogs.discord.post;

import static io.github.theonx.rooklogs.discord.post.Components.separator;
import static io.github.theonx.rooklogs.discord.post.Components.text;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** A recording that belongs to no post of a punishment. */
public record RecordingPost(Recording recording, String server) {

    public JsonArray in(RecordingState state) {
        List<JsonObject> parts = new ArrayList<>();
        parts.add(Components.withHead(recording.player(), "### Rook Recording"
                + Markdown.row("Player", Markdown.escape(recording.playerName(), 32))
                + Markdown.row("Saved", Markdown.escape(recording.reason(), 200))
                + Markdown.row("Start", "<t:" + recording.start() / 1_000 + ":f>")
                + Markdown.row("UUID", "`" + recording.player() + "`")));
        parts.add(separator());
        if (!recording.flags().isEmpty()) {
            List<FlagCount> flags = recording.flags().entrySet().stream()
                    .map(flag -> new FlagCount(flag.getKey(), flag.getValue(), ""))
                    .toList();
            parts.add(text("**Flags (" + FlagTable.total(flags) + ")**\n" + FlagTable.of(flags)));
            parts.add(separator());
        }
        parts.addAll(file(recording, state, server));
        parts.add(text(Markdown.footer(server, System.currentTimeMillis())));
        return Components.list(Components.box(Components.GOLD, parts));
    }

    static List<JsonObject> file(Recording recording, RecordingState state, String server) {
        String length = recording.length() == null ? "" : Markdown.length(recording.length()) + ", ";
        String title = "**Recording** " + length + Markdown.size(recording.bytes());
        String watch = title + "\n**Watch** `/rook replay " + Markdown.inCode(recording.id(), 200) + "`";
        return switch (state) {
            case KEPT -> List.of(text(watch));
            case ATTACHED -> List.of(text(watch), Components.file(fileName(recording)));
            case TOO_LARGE -> List.of(text(watch + "\n-# The file is too large for Discord. "
                    + Markdown.escape(server, 64) + " has it."));
            case POSTED_BY_ROOK -> List.of(text(title + "\n-# The file is in Rook's own post."));
            case MAYBE_POSTED_BY_ROOK -> List.of(text(
                    watch + "\n-# Rook posts the file itself. The command only works if it was too large for that."));
        };
    }

    /** Discord changes other characters, and the post would no longer find its file. */
    public static String fileName(Recording recording) {
        return recording.file().getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
