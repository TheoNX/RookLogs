package io.github.theonx.rooklogs.entry;

import io.github.theonx.rooklogs.config.CommandWords;
import io.github.theonx.rooklogs.config.Config;
import io.github.theonx.rooklogs.config.DatabaseConfig;
import io.github.theonx.rooklogs.config.DiscordConfig;
import io.github.theonx.rooklogs.config.KeepConfig;
import io.github.theonx.rooklogs.config.PolarStore;
import io.github.theonx.rooklogs.config.PostConfig;
import io.github.theonx.rooklogs.config.PostKind;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class Entries {

    public static final Check REACH = new Check("attack.reach", "check", "Attack (Reach)");
    public static final Client CLIENT = new Client("1.21.11", "fabric", 42);

    public static final DiscordConfig NO_DISCORD = new DiscordConfig(
            Arrays.stream(PostKind.values()).collect(Collectors.toMap(kind -> kind, _ ->
                    new PostConfig(PostConfig.Mode.OFF, Optional.empty(), List.of()))),
            Set.of(),
            false);

    private Entries() {}

    public static Config config(DatabaseConfig database, int flagDays) {
        return new Config(
                "",
                database,
                new KeepConfig(flagDays, 0),
                new CommandWords(List.of(), "logs"),
                PolarStore.AUTO,
                NO_DISCORD);
    }

    public static UUID player(int number) {
        return new UUID(0x8000_0000_0000_0000L + number, number);
    }

    public static Flag flag(Side side, int player, long createdAt) {
        return new Flag(
                side, UUID.randomUUID(), player(player), "Player" + player, createdAt, REACH, Flag.Kind.FLAG, 1.5, 1,
                true, "", "3.4 blocks", CLIENT);
    }

    public static Flag hidden(Side side, int player, long createdAt, Check check) {
        return new Flag(
                side, UUID.randomUUID(), player(player), "Player" + player, createdAt, check, Flag.Kind.FLAG, null, 3,
                false, "", "", Client.UNKNOWN);
    }

    public static Punishment ban(Side side, int player, long createdAt) {
        return new Punishment(
                side, UUID.randomUUID(), player(player), "Player" + player, createdAt, Punishment.Kind.BAN, null, null,
                "Cheating", "", "ban Player" + player, "LiteBans", "Admin", 86_400_000L, Client.UNKNOWN);
    }
}
