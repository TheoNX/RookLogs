package io.github.theonx.rooklogs.rook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ac.rook.api.alert.RookPluginAlert;
import ac.rook.api.check.RookCheck;
import ac.rook.api.check.event.RookFlaggedEvent;
import ac.rook.api.punishment.RookPunishmentType;
import ac.rook.api.punishment.event.RookExternalPunishmentEvent;
import ac.rook.api.punishment.event.RookPluginPunishmentEvent;
import ac.rook.api.user.RookDisconnectReason;
import ac.rook.api.user.RookUser;
import ac.rook.api.user.event.RookDisconnectEvent;
import ac.rook.api.version.RookClientVersion;
import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class RookEntriesTest {

    private static final long NOW = 5;

    private final RookUser user = fake(RookUser.class, Map.of(
            "uuid", new UUID(1, 2),
            "name", "Steve",
            "clientVersion", fake(RookClientVersion.class, Map.of("name", "1.21.11")),
            "brand", Optional.of("fabric"),
            "latency", Optional.of(Duration.ofMillis(48))));

    private static <T> T fake(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (_, method, _) -> {
            if (!values.containsKey(method.getName())) {
                throw new AssertionError(method + " is not set");
            }
            return values.get(method.getName());
        }));
    }

    @Test
    void aFlagHasTheCheckTheLevelAndTheClient() {
        RookCheck check = fake(RookCheck.class, Map.of("id", "attack.reach", "name", "Attack (Reach)"));
        Flag flag = RookEntries.flag(
                fake(RookFlaggedEvent.class, Map.of(
                        "user", user, "check", check, "violations", 3, "alerts", true, "reason", "Fast", "details", "3.4")),
                NOW);
        assertEquals(new Check("attack.reach", "check", "Attack (Reach)"), flag.check());
        assertEquals(3.0, flag.level());
        assertEquals(new Client("1.21.11", "fabric", 48), flag.client());
        assertTrue(flag.alerted());
    }

    @Test
    void aPluginsPunishmentNeverMixesWithACheck() {
        Punishment punishment = RookEntries.punishment(
                fake(RookPluginPunishmentEvent.class, Map.of(
                        "user", user,
                        "type", RookPunishmentType.BAN,
                        "command", "ban Steve",
                        "plugin", fake(Plugin.class, Map.of("getName", "TotemGuard")),
                        "alert", RookPluginAlert.builder("Auto Totem").violations(2).build())),
                NOW);
        assertEquals(new Check("Auto Totem", "plugin", "Auto Totem"), punishment.check());
        assertEquals("TotemGuard", punishment.source());
        assertEquals(Punishment.Kind.BAN, punishment.kind());
    }

    @Test
    void anExternalPunishmentHasWhoAndHowLong() {
        Punishment punishment = RookEntries.punishment(
                fake(RookExternalPunishmentEvent.class, Map.of(
                        "user", user,
                        "type", RookPunishmentType.MUTE,
                        "reason", "Spam",
                        "source", "LiteBans",
                        "issuedBy", Optional.of("Admin"),
                        "duration", Optional.of(Duration.ofDays(1)))),
                NOW);
        assertNull(punishment.check());
        assertEquals("Admin", punishment.issuedBy());
        assertEquals(Duration.ofDays(1).toMillis(), punishment.durationMillis());
    }

    @Test
    void aDisconnectSaysWhy() {
        Punishment punishment = RookEntries.disconnect(
                fake(RookDisconnectEvent.class, Map.of(
                        "user", user, "reason", RookDisconnectReason.OUT_OF_ORDER, "details", "pong 5")),
                NOW);
        assertEquals(Punishment.Kind.DISCONNECT, punishment.kind());
        assertEquals("Out of order", punishment.reason());
    }
}
