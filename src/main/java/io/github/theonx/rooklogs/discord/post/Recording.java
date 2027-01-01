package io.github.theonx.rooklogs.discord.post;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A recording an anticheat saved. {@code id} is what its replay command takes. */
public record Recording(
        String id,
        UUID player,
        String playerName,
        long start,
        @Nullable Duration length,
        String reason,
        Map<String, Integer> flags,
        Path file,
        long bytes) {}
