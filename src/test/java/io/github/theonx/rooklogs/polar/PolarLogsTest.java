package io.github.theonx.rooklogs.polar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class PolarLogsTest {

    private static final Check REACH = PolarChecks.local("REACH", "Reach");
    private static final Check SCAFFOLD = PolarChecks.cloud(List.of("SCAFFOLD", "AUTO_CLICKER"));

    private static PolarLogs polarLogs(String... changes) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                command: logs
                logs:
                  enabled: true
                  store: {mitigation: true, detection: true, cloud_detection: false, punishment: true}
                  mitigation: {log_types: [REACH], min_vl: 8}
                  detection: {log_types: [REACH]}
                  punishment: {log_types: [SCAFFOLD]}
                detection: {enabled: true, webhook_url: 'https://discord.com/api/webhooks/1234567890/abc', notifications: [REACH]}
                cloud_detection: {enabled: true, webhook_url: 'https://discord.com/api/webhooks/123456789012345678/abc', notifications: [SCAFFOLD]}
                punishment: {enabled: true, webhook_url: 'https://discord.com/api/webhooks/123456789012345678/abc', types_enabled: [KICK]}
                """);
        for (String change : changes) {
            yaml.set(change, false);
        }
        return new PolarLogs(yaml, () -> true);
    }

    private static Flag flag(Flag.Kind kind, Check check, double level) {
        return new Flag(
                Side.POLAR, UUID.randomUUID(), Entries.player(1), "Steve", 1, check, kind, level, 1, true, "", "",
                Client.UNKNOWN);
    }

    private static Punishment ban(Check check) {
        return new Punishment(
                Side.POLAR, UUID.randomUUID(), Entries.player(1), "Steve", 1, Punishment.Kind.BAN, check, null, "", "",
                "", "", "", null, Client.UNKNOWN);
    }

    @Test
    void onlyWhatItsConfigStoresCounts() throws Exception {
        PolarLogs logs = polarLogs();
        assertTrue(logs.stores(flag(Flag.Kind.DETECTION, REACH, 1)));
        assertFalse(logs.stores(flag(Flag.Kind.DETECTION, PolarChecks.local("PHASE", "Phase"), 1)));
        assertTrue(logs.stores(flag(Flag.Kind.MITIGATION, REACH, 8)));
        assertFalse(logs.stores(flag(Flag.Kind.MITIGATION, REACH, 7.9)));
        assertFalse(logs.stores(flag(Flag.Kind.CLOUD, SCAFFOLD, 1)));
        assertTrue(logs.stores(ban(SCAFFOLD)));
        assertFalse(logs.stores(ban(null)));
        assertTrue(PolarLogs.hasRoomFor("x".repeat(64)));
        assertFalse(PolarLogs.hasRoomFor("x".repeat(65)));
        assertFalse(polarLogs("logs.enabled").stores(ban(SCAFFOLD)));
        assertFalse(PolarLogs.NONE.stores(ban(SCAFFOLD)));
    }

    @Test
    void thePlaceholderOfItsDefaultConfigIsNoWebhook() throws Exception {
        assertEquals(Set.of(PostKind.PUNISHMENTS), polarLogs().posts());
        assertEquals(Set.of(), polarLogs("punishment.enabled").posts());
    }

    @Test
    void onlyWhatItsConfigPostsIsLeftToIt() throws Exception {
        PolarLogs logs = polarLogs();
        assertFalse(logs.posts(flag(Flag.Kind.DETECTION, REACH, 1)));
        assertTrue(logs.posts(flag(Flag.Kind.CLOUD, SCAFFOLD, 1)));
        assertFalse(logs.posts(flag(Flag.Kind.CLOUD, PolarChecks.cloud(List.of("COMBAT_BEHAVIOR")), 1)));
        assertFalse(logs.posts(ban(SCAFFOLD)));
        assertFalse(polarLogs("cloud_detection.enabled").posts(flag(Flag.Kind.CLOUD, SCAFFOLD, 1)));
    }

    @Test
    void withoutItsDatabaseItStoresNothing() throws Exception {
        assertFalse(new PolarLogs(polarLogs().config(), () -> false).stores(ban(SCAFFOLD)));
    }

    @Test
    void itTakesTheCommandAlsoWithoutStoring() throws Exception {
        assertTrue(polarLogs("logs.enabled").takesLogsCommand());
        assertFalse(polarLogs("command").takesLogsCommand());
        assertFalse(PolarLogs.NONE.takesLogsCommand());
    }
}
