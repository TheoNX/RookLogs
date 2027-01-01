package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.entry.Check;

public record CheckCount(Check check, long flags, long lastFlag) {}
