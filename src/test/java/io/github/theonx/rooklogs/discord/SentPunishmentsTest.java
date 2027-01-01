package io.github.theonx.rooklogs.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.discord.SentPunishments.Sent;
import io.github.theonx.rooklogs.discord.post.PunishmentPost;
import io.github.theonx.rooklogs.discord.post.Recording;
import io.github.theonx.rooklogs.discord.send.Message;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Side;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SentPunishmentsTest {

    private static Sent sent(long time) {
        PunishmentPost post = new PunishmentPost(Entries.ban(Side.ROOK, 1, time), List.of(), "Lobby", true);
        return new Sent(post, new Message(), new WebhookAddress("", 1, ""));
    }

    private static Recording recording(long start, long seconds) {
        return new Recording(
                "id", Entries.player(1), "Player1", start, Duration.ofSeconds(seconds), "punished", Map.of(),
                Path.of("a"), 1);
    }

    @Test
    void eachRecordingFindsThePunishmentOfItsConnection() {
        SentPunishments punishments = new SentPunishments();
        Sent warning = sent(20_000);
        Sent first = sent(40_000);
        Sent second = sent(90_000);
        List.of(warning, first, second).forEach(punishments::add);
        assertEquals(first, punishments.take(recording(10_000, 30)).orElseThrow());
        assertEquals(second, punishments.take(recording(60_000, 30)).orElseThrow());
        assertTrue(punishments.take(recording(10_000, 300)).isEmpty());
    }
}
