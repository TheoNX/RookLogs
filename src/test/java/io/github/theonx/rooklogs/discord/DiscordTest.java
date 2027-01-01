package io.github.theonx.rooklogs.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.DiscordConfig;
import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.config.PostConfig;
import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.database.Database;
import io.github.theonx.rooklogs.database.DatabaseState;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.discord.FakeDiscord.Received;
import io.github.theonx.rooklogs.discord.post.Alert;
import io.github.theonx.rooklogs.discord.post.Recording;
import io.github.theonx.rooklogs.discord.send.Webhooks;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiscordTest {

    private static final long MIB = 1024 * 1024;
    private static final RookPosts NOTHING = new RookPosts(Set.of(), true);

    @TempDir
    Path folder;

    private final List<String> lines = new CopyOnWriteArrayList<>();
    private FakeDiscord fake;
    private Database database;
    private Discord discord;

    @BeforeEach
    void start() throws Exception {
        fake = new FakeDiscord();
        Log log = new Log(line -> {}, lines::add);
        Config config = Entries.config(DatabaseConfig.sqlite(), 90);
        database = new Database(config, folder.resolve("test.db"), () -> "Lobby", log);
        database.start();
        until(() -> database.state() == DatabaseState.READY);
        discord = new Discord(
                config(PostConfig.Mode.AUTO),
                NOTHING,
                new Webhooks(database.webhookLimits(), log, Duration.ofMillis(20)),
                folder.resolve("uploads"),
                () -> "Lobby",
                Duration.ofMillis(300),
                log);
        discord.start();
    }

    @AfterEach
    void stop() {
        discord.close();
        database.close();
        fake.close();
        assertTrue(lines.stream().noneMatch(line -> line.contains("secret-token")), lines::toString);
    }

    private DiscordConfig config(PostConfig.Mode mode) {
        return config(mode, 1, false);
    }

    private DiscordConfig config(PostConfig.Mode mode, long recordings, boolean otherPlugins) {
        List<String> roles = List.of("123456789012345678", "123456789012345678");
        PostConfig post = new PostConfig(mode, Optional.of(fake.webhook(1)), roles);
        PostConfig recording = new PostConfig(mode, Optional.of(fake.webhook(recordings)), roles);
        return new DiscordConfig(
                Map.of(PostKind.PUNISHMENTS, post, PostKind.ALERTS, post, PostKind.RECORDINGS, recording),
                EnumSet.of(Punishment.Kind.BAN),
                otherPlugins);
    }

    private static void until(BooleanSupplier done) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!done.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "it took too long");
            Thread.sleep(5);
        }
    }

    private static Punishment ban(int player) {
        return new Punishment(
                Side.ROOK, UUID.randomUUID(), Entries.player(player), "Player" + player, System.currentTimeMillis(),
                Punishment.Kind.BAN, Entries.REACH, 10.0, "", "3.21 blocks", "ban Player" + player, "", "", null,
                Entries.CLIENT);
    }

    private static Punishment polarBan(int player) {
        return new Punishment(
                Side.POLAR, UUID.randomUUID(), Entries.player(player), "Player" + player, System.currentTimeMillis(),
                Punishment.Kind.BAN, null, null, "Cheating", "", "", "", "", null, Entries.CLIENT);
    }

    private Recording recording(int player, long bytes) throws Exception {
        Path file = folder.resolve("a recording of " + player + ".rook");
        try (var channel = Files.newByteChannel(
                file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            channel.position(bytes - 1).write(ByteBuffer.wrap(new byte[1]));
        }
        return new Recording(
                "id-" + player, Entries.player(player), "Player" + player, System.currentTimeMillis() - 60_000,
                Duration.ofSeconds(761), "punished", Map.of("Attack (Reach)", 3), file, bytes);
    }

    private boolean uploadsAreEmpty() {
        try (Stream<Path> files = Files.list(folder.resolve("uploads"))) {
            return files.findAny().isEmpty();
        } catch (IOException _) {
            return true;
        }
    }

    @Test
    void aBanOfPolarIsOnlyLeftToPolarLogs() throws Exception {
        discord.rookPosts(new RookPosts(Set.of(PostKind.PUNISHMENTS), true));
        discord.flag(Entries.flag(Side.ROOK, 1, System.currentTimeMillis()));
        discord.punishment(polarBan(1), true);
        until(() -> fake.messages.size() == 1);
        assertTrue(fake.messages.get("1").contains("### Polar Ban"));
        assertFalse(fake.messages.get("1").contains("Flags in the last"));

        discord.polarLogsPosts(Set.of(PostKind.PUNISHMENTS));
        discord.rookPosts(NOTHING);
        assertEquals(Discord.State.POSTED_BY_POLARLOGS, discord.state(PostKind.PUNISHMENTS, Side.POLAR));
        discord.punishment(polarBan(2), true, true);
        discord.punishment(ban(3), true);
        until(() -> fake.messages.size() == 2);
        assertTrue(fake.messages.get("2").contains("Player3"));
    }

    @Test
    void aBanThatMayHaveArrivedIsNotSentAgain() throws Exception {
        fake.refuseWith = 504;
        discord.punishment(ban(1), false);
        discord.punishment(ban(2), false);
        until(() -> lines.size() == 2);
        assertEquals(2, fake.received.size());
        assertTrue(lines.stream().allMatch(line -> line.contains("may be missing")), lines::toString);
    }

    @Test
    void aDeletedPostOfALargeRecordingKeepsTheWebhook() throws Exception {
        fake.largestFile = MIB;
        fake.uploadMillis = 500;
        discord.punishment(ban(1), true);
        discord.recording(recording(1, 3 * MIB));
        until(() -> fake.received.size() == 2);
        fake.messages.clear();
        until(this::uploadsAreEmpty);
        assertEquals(Discord.State.ON, discord.state(PostKind.PUNISHMENTS, Side.ROOK));
        assertEquals(List.of(), lines);
    }

    @Test
    void nobodyWaitsForTheStop() throws Exception {
        fake.uploadMillis = 3_000;
        discord.punishment(ban(1), true);
        discord.recording(recording(1, MIB));
        until(() -> fake.received.size() == 2);
        Thread stop = Thread.ofPlatform().start(discord::close);
        long slowest = 0;
        while (stop.isAlive()) {
            long start = System.nanoTime();
            discord.punishment(ban(2), false);
            slowest = Math.max(slowest, System.nanoTime() - start);
            Thread.sleep(5);
        }
        assertTrue(slowest < Duration.ofMillis(200).toNanos(), "" + slowest);
    }

    @Test
    void whatComesAfterTheStopIsLeftOut() throws Exception {
        discord.close();
        discord.punishment(ban(1), true);
        discord.alert(new Alert(
                Side.POLAR, Entries.player(1), "Steve", Entries.CLIENT, "Reach", 1, null, "", System.currentTimeMillis()));
        discord.recording(recording(1, MIB));
        assertEquals(0, fake.messages.size());
        assertEquals(List.of(), lines);
    }

    @Test
    void alertsOfBothAnticheatsAreTwoPosts() throws Exception {
        for (Side side : Side.values()) {
            discord.alert(new Alert(
                    side, Entries.player(1), "Steve", Entries.CLIENT, "Reach", 1, null, "", System.currentTimeMillis()));
        }
        until(() -> fake.messages.size() == 2);
        assertEquals(1, fake.messages.values().stream().filter(post -> post.contains("Steve (Polar)")).count());
    }

    @Test
    void aBanIsPostedAtOnceAndGetsItsRecording() throws Exception {
        discord.flag(Entries.flag(Side.ROOK, 1, System.currentTimeMillis()));
        discord.punishment(ban(1), true);
        until(() -> fake.messages.size() == 1);
        assertTrue(fake.messages.get("1").contains("follows in the last post before the player leaves"));
        assertTrue(fake.messages.get("1").contains("Flags in the last 10 minutes (1)"));

        discord.recording(recording(1, 3 * MIB));
        until(() -> fake.received.size() == 3 && uploadsAreEmpty());
        assertEquals(List.of("POST", "PATCH", "PATCH"), fake.received.stream().map(Received::method).toList());
        assertTrue(fake.received.get(1).body().contains("/rook replay id-1"));
        assertFalse(fake.received.get(1).hasFile());
        assertTrue(fake.received.get(2).body().contains("attachment://a_recording_of_1.rook"));
        assertTrue(fake.received.get(2).body().contains("filename=\"a_recording_of_1.rook\""));
        assertEquals(1, fake.messages.size());
        assertEquals(List.of(), lines);
    }

    @Test
    void theRecordingOfADeletedPostIsAPostOfItsOwn() throws Exception {
        discord.punishment(ban(1), true);
        until(() -> fake.messages.size() == 1);
        fake.messages.clear();
        discord.recording(recording(1, MIB));
        until(() -> fake.accepted().size() == 3 && uploadsAreEmpty());
        assertTrue(fake.messages.get("2").contains("Rook Recording"));
        assertTrue(fake.received.getLast().hasFile() && fake.received.getLast().message().equals("2"));
        assertEquals(List.of(), lines);
    }

    @Test
    void aFileThatIsTooLargeLeavesThePostAndIsNotTriedAgain() throws Exception {
        fake.largestFile = 20 * MIB;
        discord.punishment(ban(1), true);
        discord.recording(recording(1, 25 * MIB));
        until(() -> fake.messages.getOrDefault("1", "").contains("too large"));
        assertTrue(fake.messages.get("1").contains("/rook replay id-1"));
        assertEquals(413, fake.received.get(2).status());

        discord.recording(recording(2, 25 * MIB));
        until(() -> fake.messages.getOrDefault("2", "").contains("too large"));
        assertEquals(1, fake.received.stream().filter(Received::hasFile).count());
        assertEquals(20 * MIB, database.webhookLimits().find(1).orElseThrow().bytes());
        assertEquals(List.of(), lines);
    }

    @Test
    void theCheckFindsTheLimitAndLeavesNothing() throws Exception {
        fake.largestFile = 51 * MIB;
        List<Long> found = new CopyOnWriteArrayList<>();
        discord.webhooks().values().forEach(webhook -> {
            assertTrue(webhook.check(limit -> found.add(limit.orElseThrow().bytes())));
            assertFalse(webhook.check(_ -> {}));
        });
        until(() -> !found.isEmpty());
        assertEquals(List.of(50 * MIB), found);
        assertEquals(1, fake.received.stream().filter(request -> request.method().equals("DELETE")).count());
    }

    @Test
    void aBurstIsSentInItsOrderWithoutARefusal() throws Exception {
        for (int player = 1; player <= 17; player++) {
            discord.punishment(ban(player), false);
        }
        until(() -> fake.accepted().size() == 17);
        assertEquals(17, fake.received.size());
        for (int player = 1; player <= 17; player++) {
            assertTrue(fake.received.get(player - 1).body().contains("ban Player" + player + "`"));
        }
    }

    @Test
    void theAlertsOfAPlayerAreOnePost() throws Exception {
        for (String check : List.of("Fly", "Fly", "Reach")) {
            discord.alert(new Alert(
                    Side.ROOK, Entries.player(1), "Steve", Entries.CLIENT, check, 2, 5.0, "0.4", System.currentTimeMillis()));
        }
        until(() -> fake.messages.size() == 1);
        assertTrue(fake.messages.get("1").contains("**Fly** ×4, level 5"));
        assertTrue(fake.messages.get("1").contains("**Reach** ×2, level 5"));
    }

    @Test
    void aRefusedWebhookIsLeftAloneUntilTheReload() throws Exception {
        fake.refuseWith = 404;
        discord.punishment(ban(1), false);
        until(() -> discord.state(PostKind.PUNISHMENTS, Side.ROOK) == Discord.State.REFUSED);
        discord.punishment(ban(2), false);
        Thread.sleep(100);
        assertEquals(1, fake.received.size());
        assertEquals(1, lines.size(), lines::toString);

        fake.refuseWith = 0;
        discord.reload(config(PostConfig.Mode.AUTO));
        discord.punishment(ban(3), false);
        until(() -> fake.messages.size() == 1);
    }

    @Test
    void anOutageIsLoggedOnceAndTheNextPostIsSent() throws Exception {
        fake.refuseWith = 503;
        discord.punishment(ban(1), false);
        discord.punishment(ban(2), false);
        until(() -> fake.received.size() == 6);
        until(() -> lines.size() == 1);
        fake.refuseWith = 0;
        discord.punishment(ban(3), false);
        until(() -> fake.messages.size() == 1);
        assertEquals(1, lines.size(), lines::toString);
    }

    @Test
    void autoLeavesToRookWhatItPosts() throws Exception {
        discord.rookPosts(new RookPosts(Set.of(PostKind.PUNISHMENTS, PostKind.RECORDINGS), true));
        discord.punishment(ban(1), true);
        assertEquals(Discord.State.POSTED_BY_ROOK, discord.state(PostKind.PUNISHMENTS, Side.ROOK));
        discord.rookPosts(new RookPosts(Set.of(PostKind.RECORDINGS), true));
        discord.punishment(ban(2), true);
        discord.recording(recording(2, MIB));
        until(() -> fake.received.size() == 2);
        assertTrue(fake.messages.get("1").contains("in Rook's own post"));
        discord.reload(config(PostConfig.Mode.ON));
        assertEquals(Discord.State.ON, discord.state(PostKind.RECORDINGS, Side.ROOK));
    }

    @Test
    void whatRookNeverPostsIsNotLeftToIt() throws Exception {
        discord.reload(config(PostConfig.Mode.AUTO, 1, true));
        discord.rookPosts(new RookPosts(Set.of(PostKind.PUNISHMENTS), true));
        discord.punishment(ban(1), false);
        discord.punishment(Entries.ban(Side.ROOK, 2, System.currentTimeMillis()), false);
        until(() -> fake.messages.size() == 1);
        assertTrue(fake.messages.get("1").contains("Player2"));
    }

    @Test
    void aRecordingNeverGoesToARefusedWebhook() throws Exception {
        discord.reload(config(PostConfig.Mode.AUTO, 2, false));
        fake.refused = 1;
        discord.punishment(ban(1), true);
        until(() -> discord.state(PostKind.PUNISHMENTS, Side.ROOK) == Discord.State.REFUSED);
        discord.recording(recording(1, MIB));
        until(() -> fake.accepted().size() == 2);
        assertTrue(fake.messages.get("1").contains("Rook Recording"));
    }

    @Test
    void aLargeRecordingOfRookKeepsItsCommand() throws Exception {
        discord.rookPosts(new RookPosts(Set.of(PostKind.RECORDINGS), true));
        discord.punishment(ban(1), true);
        discord.recording(recording(1, 35 * MIB));
        until(() -> fake.received.size() == 2);
        assertTrue(fake.messages.get("1").contains("/rook replay id-1"));
        assertTrue(fake.messages.get("1").contains("only works if it was too large"));
    }

    @Test
    void aRecordingThatIsTooLargePingsAsWell() throws Exception {
        discord.recording(recording(1, 130 * MIB));
        until(() -> fake.messages.size() == 1);
        assertTrue(fake.messages.get("1").contains("<@&123456789012345678>"));
        assertTrue(fake.messages.get("1").contains("too large for Discord"));
    }

    @Test
    void aFailedCallbackDoesNotEndTheUploads() throws Exception {
        discord.webhooks().values().forEach(webhook -> webhook.check(_ -> {
            throw new IllegalStateException("the sender is gone");
        }));
        discord.recording(recording(1, MIB));
        until(() -> fake.messages.values().stream().anyMatch(body -> body.contains("attachment://a_recording_of_1.rook")));
        assertEquals(1, lines.size(), lines::toString);
    }

    @Test
    void aRemovedWebhookLeavesNoFiles() throws Exception {
        fake.uploadMillis = 8_000;
        for (int player = 1; player <= 3; player++) {
            discord.recording(recording(player, MIB));
        }
        until(() -> fake.messages.size() == 3);
        discord.reload(Entries.NO_DISCORD);
        until(this::uploadsAreEmpty);
        until(() -> lines.stream().anyMatch(line -> line.startsWith("Gave up the files of 3 recordings")));
    }

    @Test
    void theStopSendsWhatWaitsButNoFiles() throws Exception {
        fake.uploadMillis = 3_000;
        discord.punishment(ban(1), true);
        discord.recording(recording(1, MIB));
        until(() -> fake.received.size() == 2);
        discord.alert(new Alert(
                Side.ROOK, Entries.player(2), "Alex", Entries.CLIENT, "Fly", 1, 5.0, "", System.currentTimeMillis()));
        long start = System.nanoTime();
        discord.close();
        assertTrue(System.nanoTime() - start < Duration.ofSeconds(2).toNanos());
        assertTrue(fake.messages.get("2").contains("Alex"));
    }

    @Test
    void onlyWhatTheConfigNamesIsPosted() throws Exception {
        discord.punishment(Entries.ban(Side.ROOK, 1, System.currentTimeMillis()), false);
        discord.punishment(ban(2), false);
        until(() -> fake.messages.size() == 1);
        assertTrue(fake.messages.get("1").contains("ban Player2"));
    }
}
