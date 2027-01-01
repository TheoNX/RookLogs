package io.github.theonx.rooklogs.polar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Entries;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import top.polar.api.check.cloud.CloudCheck;
import top.polar.api.user.User;
import top.polar.api.user.connection.ClientVersion;
import top.polar.api.user.connection.PlayerConnection;
import top.polar.api.user.event.CloudDetectionEvent;
import top.polar.api.user.event.DetectionAlertEvent;
import top.polar.api.user.event.PunishmentEvent;
import top.polar.api.user.event.type.CheckType;
import top.polar.api.user.event.type.CloudCheckType;
import top.polar.api.user.event.type.PunishmentType;

class PolarEntriesTest {

    private final User user = fake(User.class, Map.of(
            "uuid", Entries.player(1),
            "username", "Steve",
            "clientVersion", fake(ClientVersion.class, Map.of("name", "1.21.11", "brand", "fabric")),
            "connection", fake(PlayerConnection.class, Map.of("latency", 48L))));

    private static <T> T fake(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (_, method, _) -> values.get(method.getName())));
    }

    @Test
    void aDetectionHasNoFormatting() {
        Flag flag = PolarEntries.flag(
                DetectionAlertEvent.builder()
                        .user(user)
                        .check(fake(top.polar.api.check.Check.class, Map.of(
                                "type", CheckType.MOVEMENT, "name", "Speed", "violationLevel", 12.5)))
                        .details("<gray>Offset: <#6ea2e2>0.4\n§7Ticks: &c3 <dark_gray>")
                        .build(),
                5);
        assertEquals(new Check("movement.speed", Check.OWN, "Movement (Speed)"), flag.check());
        assertEquals("Offset: 0.4 Ticks: 3", flag.details());
        assertEquals(12.5, flag.level());
        assertEquals(new Client("1.21.11", "fabric", 48), flag.client());
        assertTrue(flag.alerted());
    }

    @Test
    void theHoverOfAnAlertIsCutToWhatTheCheckSays() {
        String hover = """
                <gray> Username: <#6ea2e2>Steve
                <gray> Position: <#6ea2e2>x: 162.22 y: 62.50 z: 172.96
                <gray> Debug info: <#6ea2e2>Interacted with player out of range
                 distance: 3.675 allowed: 3.000

                Click to teleport""";
        assertEquals("Interacted with player out of range\n distance: 3.675 allowed: 3.000", PolarText.details(hover));
        assertEquals("", PolarText.details(null));
    }

    @Test
    void aCloudDetectionHasItsTags() {
        Flag flag = PolarEntries.flag(
                CloudDetectionEvent.builder()
                        .user(user)
                        .check(fake(CloudCheck.class, Map.of(
                                "type", CloudCheckType.AUTO_CLICKER, "tags", Set.of("Constant"))))
                        .build(),
                5);
        assertEquals("Auto Clicker", flag.check().name());
        assertEquals("Constant", flag.details());
        assertNull(flag.level());
    }

    @Test
    void severalCloudChecksOfABanAreOne() {
        Punishment ban = punishment(Set.of(CloudCheckType.SCAFFOLD, CloudCheckType.AUTO_CLICKER));
        assertEquals("Auto Clicker, Scaffold", ban.check().name());
        assertEquals(List.of("AUTO_CLICKER", "SCAFFOLD"), PolarChecks.types(ban.check()));
        assertEquals("Cheating", ban.reason());
        assertEquals(Side.POLAR, ban.side());
        assertNull(punishment(Set.of()).check());
    }

    private Punishment punishment(Set<CloudCheckType> checks) {
        return PolarEntries.punishment(
                PunishmentEvent.builder()
                        .user(user)
                        .type(PunishmentType.BAN)
                        .cloudCheckTypes(checks)
                        .reason("§cCheating")
                        .build(),
                5);
    }

    @Test
    void theCommandOfABanIsNoSecondBan() {
        PolarPunishments punishments = new PolarPunishments();
        punishments.add(Entries.ban(Side.POLAR, 1, 10_000), true, true);
        assertTrue(punishments.takeBehind(Entries.ban(Side.ROOK, 1, 16_000)).isEmpty());
        assertTrue(punishments.takeBehind(Entries.ban(Side.ROOK, 2, 12_000)).isEmpty());
        assertTrue(punishments.takeBehind(Entries.ban(Side.ROOK, 1, 12_000)).orElseThrow().isStored());
        assertTrue(punishments.takeBehind(Entries.ban(Side.ROOK, 1, 12_000)).isEmpty());
        assertTrue(punishments.takeUnsaved(Entries.player(1)).isPresent());
        assertTrue(punishments.takeUnsaved(Entries.player(1)).isEmpty());
    }

    @Test
    void aBanMayShowAsAKickOnly() {
        PolarPunishments punishments = new PolarPunishments();
        punishments.add(Entries.ban(Side.POLAR, 1, 10_000), true, false);
        Punishment ban = Entries.ban(Side.ROOK, 1, 11_000);
        Punishment kick = new Punishment(
                ban.side(), ban.id(), ban.player(), ban.playerName(), ban.createdAt(), Punishment.Kind.KICK, null, null,
                "", "", "", "", "", null, ban.client());
        assertTrue(punishments.takeBehind(kick).isPresent());
        punishments.add(new Punishment(
                Side.POLAR, ban.id(), ban.player(), ban.playerName(), 10_000, Punishment.Kind.KICK, null, null,
                "", "", "", "", "", null, ban.client()), true, false);
        assertTrue(punishments.takeBehind(ban).isEmpty());
    }
}
