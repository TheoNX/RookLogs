package io.github.theonx.rooklogs.polar;

import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Client;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;
import top.polar.api.user.User;
import top.polar.api.user.event.CloudDetectionEvent;
import top.polar.api.user.event.DetectionAlertEvent;
import top.polar.api.user.event.MitigationEvent;
import top.polar.api.user.event.PunishmentEvent;
import top.polar.api.user.event.type.PunishmentType;

/** Turns Polar's events into entries. */
final class PolarEntries {

    private PolarEntries() {}

    static Flag flag(DetectionAlertEvent event, long now) {
        return flag(event.user(), check(event.check()), Flag.Kind.DETECTION,
                event.check().violationLevel(), event.details(), now);
    }

    static Flag flag(MitigationEvent event, long now) {
        return flag(event.user(), check(event.check()), Flag.Kind.MITIGATION,
                event.check().violationLevel(), event.details(), now);
    }

    static Flag flag(CloudDetectionEvent event, long now) {
        return flag(event.user(), PolarChecks.cloud(names(Set.of(event.check().type()))), Flag.Kind.CLOUD,
                null, String.join(", ", event.check().tags()), now);
    }

    static Punishment punishment(PunishmentEvent event, long now) {
        Collection<String> checks = names(event.cloudCheckTypes());
        return new Punishment(
                Side.POLAR,
                randomId(),
                event.user().uuid(),
                event.user().username(),
                now,
                event.type() == PunishmentType.BAN ? Punishment.Kind.BAN : Punishment.Kind.KICK,
                checks.isEmpty() ? null : PolarChecks.cloud(checks),
                null,
                PolarText.plain(event.reason()),
                "",
                "",
                "",
                "",
                null,
                client(event.user()));
    }

    private static Flag flag(
            User user, Check check, Flag.Kind kind, @Nullable Double level, @Nullable String details, long now) {
        return new Flag(
                Side.POLAR, randomId(), user.uuid(), user.username(), now, check, kind, level, 1,
                kind != Flag.Kind.MITIGATION, "", PolarText.details(details), client(user));
    }

    private static Check check(top.polar.api.check.Check check) {
        return PolarChecks.local(check.type().name(), PolarText.plain(check.name()));
    }

    private static Client client(User user) {
        return new Client(
                PolarText.plain(user.clientVersion().name()),
                PolarText.plain(user.clientVersion().brand()),
                (int) user.connection().latency());
    }

    private static Collection<String> names(Collection<? extends Enum<?>> constants) {
        return constants.stream().map(Enum::name).toList();
    }

    private static UUID randomId() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new UUID(random.nextLong(), random.nextLong());
    }
}
