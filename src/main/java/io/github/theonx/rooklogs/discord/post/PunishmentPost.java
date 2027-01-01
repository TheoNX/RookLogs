package io.github.theonx.rooklogs.discord.post;

import static io.github.theonx.rooklogs.discord.post.Components.separator;
import static io.github.theonx.rooklogs.discord.post.Components.text;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.list.Format;
import java.util.ArrayList;
import java.util.List;

/** A punishment with the flags before it. {@code isRecorded}: a recording of the player will follow. */
public record PunishmentPost(Punishment punishment, List<FlagCount> flags, String server, boolean isRecorded) {

    private static final String RECORDING_FOLLOWS =
            "**Recording** follows in the last post before the player leaves, unless the server stops first";

    public JsonArray first() {
        return post(isRecorded ? List.of(text(RECORDING_FOLLOWS)) : List.of());
    }

    public JsonArray with(Recording recording, RecordingState state) {
        return post(RecordingPost.file(recording, state, server));
    }

    private JsonArray post(List<JsonObject> recording) {
        List<JsonObject> parts = new ArrayList<>();
        parts.add(Components.withHead(punishment.player(), title() + rows()));
        if (!flags.isEmpty()) {
            parts.add(separator());
            parts.add(text("**Flags in the last 10 minutes (" + FlagTable.total(flags) + ")**\n" + FlagTable.of(flags)));
        }
        if (!recording.isEmpty()) {
            parts.add(separator());
            parts.addAll(recording);
        }
        parts.add(text(command() + Markdown.footer(server, punishment.createdAt())));
        return Components.list(Components.box(Components.RED, parts));
    }

    private String title() {
        return "### " + Format.name(punishment.side()) + " " + Format.name(punishment.kind());
    }

    private String rows() {
        return Markdown.row("Player", Markdown.escape(punishment.playerName(), 32))
                + check()
                + Markdown.optionalRow("Reason", punishment.reason(), 200)
                + Markdown.optionalRow("Details", punishment.details(), 200)
                + Markdown.optionalRow("Plugin", punishment.source(), 64)
                + Markdown.optionalRow("By", punishment.issuedBy(), 64)
                + duration()
                + Markdown.row("Client", Markdown.client(punishment.client()));
    }

    private String check() {
        if (punishment.check() == null) {
            return "";
        }
        String level = punishment.level() == null ? "" : ", level " + Format.level(punishment.level());
        return Markdown.row("Check", Markdown.escape(punishment.check().name(), 64) + level);
    }

    private String duration() {
        return punishment.durationMillis() == null
                ? ""
                : Markdown.row("Duration", Format.duration(punishment.durationMillis()));
    }

    private String command() {
        return punishment.command().isBlank() ? "" : "-# " + Markdown.code(punishment.command(), 300) + "\n";
    }
}
