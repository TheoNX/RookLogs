package io.github.theonx.rooklogs.database.read;

import java.util.UUID;

public record StoredPlayer(UUID uuid, String name, long lastSeen) {}
