package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.discord.SentPunishments.Sent;
import io.github.theonx.rooklogs.discord.post.Recording;
import io.github.theonx.rooklogs.discord.post.RecordingPost;
import io.github.theonx.rooklogs.discord.post.RecordingState;
import io.github.theonx.rooklogs.discord.send.Content;
import io.github.theonx.rooklogs.discord.send.Message;
import io.github.theonx.rooklogs.discord.send.Upload;
import io.github.theonx.rooklogs.entry.Side;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Adds a recording to the post of its punishment, or posts it alone. */
final class RecordingPosts {

    private static final long MIB = 1024 * 1024;
    private static final long ALWAYS_FITS = 20 * MIB;
    private static final long NEVER_FITS = 100 * MIB;

    private final PostRules rules;
    private final Outbox outbox;
    private final SentPunishments punishments;
    private final UploadFolder uploads;
    private final Supplier<String> server;
    private final Log log;

    RecordingPosts(
            PostRules rules,
            Outbox outbox,
            SentPunishments punishments,
            UploadFolder uploads,
            Supplier<String> server,
            Log log) {
        this.rules = rules;
        this.outbox = outbox;
        this.punishments = punishments;
        this.uploads = uploads;
        this.server = server;
        this.log = log;
    }

    void add(Recording recording) {
        Optional<Sent> punishment = punishments.take(recording).filter(sent -> rules.isWorking(sent.webhook()));
        Discord.State state = rules.state(PostKind.RECORDINGS, Side.ROOK);
        if (state == Discord.State.OFF) {
            return;
        }
        boolean isRooks = state == Discord.State.POSTED_BY_ROOK;
        if (punishment.isPresent()) {
            addTo(punishment.get(), recording, isRooks);
        } else if (!isRooks) {
            rules.address(PostKind.RECORDINGS).ifPresent(address -> postAlone(address, recording));
        }
    }

    private void addTo(Sent sent, Recording recording, boolean isRooks) {
        RecordingPost alone = new RecordingPost(recording, server.get());
        Function<RecordingState, Content> content =
                state -> new Content(sent.post().with(recording, state), alone.in(state));
        outbox.edit(
                sent.webhook(),
                sent.message(),
                content.apply(isRooks ? postedByRook(recording) : first(recording)),
                isRooks ? null : upload(recording, content));
    }

    private void postAlone(WebhookAddress address, Recording recording) {
        RecordingPost post = new RecordingPost(recording, server.get());
        outbox.post(
                PostKind.RECORDINGS,
                address,
                new Message(),
                post.in(first(recording)),
                upload(recording, state -> Content.first(post.in(state))));
    }

    private static RecordingState first(Recording recording) {
        return recording.bytes() <= NEVER_FITS ? RecordingState.KEPT : RecordingState.TOO_LARGE;
    }

    // Rook does not tell whether Discord took the file, and only deletes it if so
    private RecordingState postedByRook(Recording recording) {
        if (!rules.rookDeletesRecordings()) {
            return RecordingState.KEPT;
        }
        return recording.bytes() <= ALWAYS_FITS ? RecordingState.POSTED_BY_ROOK : RecordingState.MAYBE_POSTED_BY_ROOK;
    }

    private @Nullable Upload upload(Recording recording, Function<RecordingState, Content> content) {
        if (recording.bytes() > NEVER_FITS) {
            return null;
        }
        try {
            return new Upload(
                    uploads.keep(recording.file()),
                    RecordingPost.fileName(recording),
                    recording.bytes(),
                    content.apply(RecordingState.ATTACHED),
                    content.apply(RecordingState.TOO_LARGE));
        } catch (IOException failure) {
            log.error().accept("Failed to read a recording of " + recording.playerName() + ": " + failure);
            return null;
        }
    }
}
