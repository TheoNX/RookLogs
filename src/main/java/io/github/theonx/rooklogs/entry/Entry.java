package io.github.theonx.rooklogs.entry;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public sealed interface Entry permits Flag, Punishment {

    Side side();

    UUID id();

    @Nullable Check check();

    UUID player();

    String playerName();

    long createdAt();
}
