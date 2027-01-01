package io.github.theonx.rooklogs.discord.post;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PostLookTest {

    private static final String LONG = "*".repeat(2_000);

    private static int length(JsonElement element) {
        if (element.isJsonArray()) {
            return element.getAsJsonArray().asList().stream().mapToInt(PostLookTest::length).sum();
        }
        if (!(element instanceof JsonObject json)) {
            return 0;
        }
        int own = json.has("content") ? json.get("content").getAsString().length() : 0;
        return own + (json.has("components") ? length(json.get("components")) : 0);
    }

    @Test
    void theLongestPostsFitDiscord() {
        List<FlagCount> flags = new ArrayList<>();
        AlertPost alerts = null;
        for (int i = 0; i < 30; i++) {
            flags.add(new FlagCount(i + LONG, 1_000 + i, LONG));
            Alert alert = new Alert(
                    Side.ROOK, Entries.player(1), LONG, new Client(LONG, LONG, 9_999), i + LONG, 1_000, 1_000.0, LONG, 1);
            if (alerts == null) {
                alerts = new AlertPost(alert);
            } else {
                alerts.add(alert);
            }
        }
        Punishment ban = new Punishment(
                Side.ROOK, UUID.randomUUID(), Entries.player(1), LONG, 1, Punishment.Kind.BAN,
                new Check(LONG, "check", LONG), 1_000.0, LONG, LONG, LONG, LONG, LONG, 1L, new Client(LONG, LONG, 1));
        Recording recording = new Recording(
                LONG, Entries.player(1), LONG, 1, Duration.ofHours(30), LONG, Map.of(LONG, 1), Path.of("a"), 1);
        assertTrue(length(alerts.on(LONG)) < 4_000, "" + length(alerts.on(LONG)));
        assertTrue(length(new PunishmentPost(ban, flags, LONG, true).with(recording, RecordingState.TOO_LARGE)) < 4_000);
        assertTrue(length(new RecordingPost(recording, LONG).in(RecordingState.TOO_LARGE)) < 4_000);
    }

    @Test
    void whatAClientSaysIsOnlyText() {
        assertEquals("\\@everyone \\*\\*x\\*\\* \\[a\\]\\(http\\:\\/\\/b\\)", Markdown.escape("@everyone **x** [a](http://b)", 99));
        assertEquals("`a'b`", Markdown.code("a`b", 9));
        assertEquals("ab…", Markdown.escape("abc", 2));
    }

    @Test
    void lengthsAndSizesAreShort() {
        assertEquals("12:41", Markdown.length(Duration.ofSeconds(761)));
        assertEquals("1:02:03", Markdown.length(Duration.ofSeconds(3_723)));
        assertEquals("3.5 MiB", Markdown.size(3_670_016));
        assertEquals("54 KiB", Markdown.size(55_800));
    }
}
