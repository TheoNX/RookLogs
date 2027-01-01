package io.github.theonx.rooklogs.database;

import java.util.function.Consumer;

public record Log(Consumer<String> info, Consumer<String> error) {}
