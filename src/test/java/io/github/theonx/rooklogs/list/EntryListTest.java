package io.github.theonx.rooklogs.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.database.Connections;
import io.github.theonx.rooklogs.database.Tables;
import io.github.theonx.rooklogs.database.read.EntryReader;
import io.github.theonx.rooklogs.database.read.StoredPlayer;
import io.github.theonx.rooklogs.database.read.TimeLimit;
import io.github.theonx.rooklogs.database.write.Stored;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Side;
import io.github.theonx.rooklogs.message.MessageFile;
import io.github.theonx.rooklogs.message.Messages;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EntryListTest {

    private static final long MINUTE = Duration.ofMinutes(1).toMillis();
    private static final long NOW = 100_000 * MINUTE;
    private static final Set<Side> BOTH = EnumSet.allOf(Side.class);

    @TempDir
    Path folder;

    private Connections connections;
    private Messages messages;
    private EntryReader reader;
    private EntryList list;

    @BeforeEach
    void open() throws Exception {
        connections = new Connections(DatabaseConfig.sqlite(), folder.resolve("test.db"));
        reader = new EntryReader(connections.open(), connections.dialect(), new TimeLimit(Duration.ofSeconds(5)));
        list = new EntryList(reader);
        messages = MessageFile.read(folder, line -> fail(line));
    }

    @AfterEach
    void close() throws Exception {
        reader.close();
    }

    private ListPage page(int player, Set<Side> visible, String filters) throws Exception {
        StoredPlayer found = list.player("Player" + player, visible).orElseThrow();
        return list.page(found, visible, Filters.parse(filters), NOW);
    }

    private String text(ListPage page) throws Exception {
        return PlainTextComponentSerializer.plainText().serialize(message(page));
    }

    private Component message(ListPage page) throws Exception {
        return new ListMessage(messages, "/ac logs", NOW).page(page);
    }

    @Test
    void aPageIsFilledWithLinesOfManyFlags() throws Exception {
        List<Entry> entries = new ArrayList<>();
        for (int minute = 1; minute <= 12; minute++) {
            for (int flag = 0; flag < 700; flag++) {
                entries.add(Entries.flag(Side.ROOK, 1, NOW - minute * 2 * MINUTE + flag));
            }
        }
        Stored.store(connections, entries);
        ListPage first = page(1, BOTH, "");
        assertEquals(10, first.groups().size());
        assertTrue(first.groups().stream().allMatch(group -> group.count() == 700));
        assertTrue(first.hasNext());
        ListPage second = page(1, BOTH, "2");
        assertEquals(2, second.groups().size());
        assertFalse(second.hasNext());
        assertTrue(page(1, BOTH, "3").groups().isEmpty());
    }

    @Test
    void verboseListsEveryFlagOnItsOwn() throws Exception {
        Stored.store(connections, List.of(
                Entries.flag(Side.ROOK, 1, NOW - 2_000), Entries.flag(Side.ROOK, 1, NOW - 4_000)));
        assertEquals(1, page(1, BOTH, "").groups().size());
        String text = text(page(1, BOTH, "-v"));
        assertTrue(text.contains("2s ago") && text.contains("4s ago") && !text.contains("3.4 blocks"), text);
    }

    @Test
    void theOtherSideIsNeverMentioned() throws Exception {
        Stored.store(connections, List.of(
                Entries.flag(Side.ROOK, 1, NOW - MINUTE), Entries.ban(Side.POLAR, 1, NOW)));
        assertTrue(text(page(1, BOTH, "")).contains("All 2 | Rook 1 | Polar 1"));
        String rook = text(page(1, Set.of(Side.ROOK), ""));
        assertTrue(rook.contains("Rook 1") && !rook.contains("Polar") && !rook.contains("All"), rook);
        assertEquals(NOW - MINUTE, list.player("Player1", Set.of(Side.ROOK)).orElseThrow().lastSeen());
        Stored.store(connections, List.of(Entries.ban(Side.POLAR, 2, NOW)));
        assertTrue(list.player("Player2", Set.of(Side.ROOK)).isEmpty());
    }

    @Test
    void ofSeveralWithTheSameNameItIsTheLastWithAnEntry() throws Exception {
        Flag polars = Entries.flag(Side.POLAR, 2, NOW);
        Stored.store(connections, List.of(
                Entries.flag(Side.ROOK, 1, NOW - MINUTE),
                new Flag(
                        polars.side(), polars.id(), polars.player(), "Player1", NOW, polars.check(), polars.kind(), 1.0, 1,
                        true, "", "", polars.client())));
        assertEquals(Entries.player(2), list.player("Player1", BOTH).orElseThrow().uuid());
        assertEquals(Entries.player(1), list.player("Player1", Set.of(Side.ROOK)).orElseThrow().uuid());
    }

    @Test
    void hiddenFlagsAreCountedAndShownOnRequest() throws Exception {
        Check fly = new Check("fly", "check", "Fly");
        Stored.store(connections, List.of(
                Entries.flag(Side.ROOK, 1, NOW - 3 * MINUTE), Entries.hidden(Side.ROOK, 1, NOW - MINUTE, fly)));
        String text = text(page(1, BOTH, ""));
        assertTrue(text.contains("3 mitigations and flags without an alert are hidden") && !text.contains("Fly"), text);
        String all = text(page(1, BOTH, "flags:all"));
        assertTrue(all.contains("1m ago [Rook] Fly ×3") && !all.contains("hidden"), all);
    }

    @Test
    void whatAClientSendsIsNoFormatting() throws Exception {
        String evil = "<click:run_command:'/op me'><red>x";
        Stored.store(connections, List.of(new Flag(
                Side.ROOK, UUID.randomUUID(), Entries.player(1), "Player1", NOW, new Check("a", "check", evil),
                Flag.Kind.FLAG, 1.0, 1, true, evil, evil, new Client(evil, evil, 1))));
        Component message = message(page(1, BOTH, ""));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(message).contains(evil));
        assertFalse(clicks(message).contains("/op me"));
    }

    private static List<String> clicks(Component component) {
        List<String> clicks = new ArrayList<>();
        if (component.clickEvent() != null
                && component.clickEvent().payload() instanceof ClickEvent.Payload.Text text) {
            clicks.add(text.value());
        }
        component.children().forEach(child -> clicks.addAll(clicks(child)));
        return clicks;
    }

    @Test
    void theButtonsRunTheSameList() throws Exception {
        Stored.store(connections, List.of(Entries.flag(Side.ROOK, 1, NOW), Entries.flag(Side.POLAR, 1, NOW)));
        String start = "/ac logs " + Entries.player(1);
        List<String> clicks = clicks(message(page(1, BOTH, "from:rook time:1d")));
        assertTrue(clicks.contains(start + " time:1d"), clicks::toString);
        assertTrue(clicks.contains(start + " from:polar time:1d"), clicks::toString);
        assertTrue(clicks.contains(start + " from:rook check:=check:attack.reach time:1d -v"), clicks::toString);
    }

    @Test
    void aKindOfANewerVersionIsListedAsOther() throws Exception {
        Stored.store(connections, List.of(Entries.ban(Side.ROOK, 1, NOW)));
        try (Connection connection = connections.open()) {
            Tables.execute(connection, "UPDATE rooklogs_rook_punishment SET kind = 'jail'");
        }
        assertEquals(1, page(1, BOTH, "type:other").groups().size());
        assertTrue(page(1, BOTH, "type:ban").groups().isEmpty());
        StoredPlayer player = list.player("Player1", BOTH).orElseThrow();
        assertEquals(1, list.overview(player, BOTH).punishments().size());
    }

    @Test
    void theOverviewHasPunishmentsAndEveryCheck() throws Exception {
        Stored.store(connections, List.of(
                Entries.flag(Side.ROOK, 1, NOW - MINUTE),
                Entries.hidden(Side.POLAR, 1, NOW, new Check("fly", "check", "Fly")),
                Entries.ban(Side.ROOK, 1, NOW)));
        StoredPlayer player = list.player(Entries.player(1).toString(), BOTH).orElseThrow();
        String text = PlainTextComponentSerializer.plainText().serialize(
                new OverviewMessage(messages, "/ac logs", NOW).overview(list.overview(player, BOTH)));
        assertTrue(text.contains("Ban Cheating"), text);
        assertTrue(text.contains("[Polar] Fly ×3"), text);
        assertTrue(text.indexOf("Fly") < text.indexOf("Attack (Reach)"), text);
    }
}
