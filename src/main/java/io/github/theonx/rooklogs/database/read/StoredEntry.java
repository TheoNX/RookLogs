package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Punishment;
import java.util.Comparator;

public record StoredEntry(Entry entry, String server) {

    // a punishment follows from the flags of the same moment
    public static final Comparator<StoredEntry> NEWEST_FIRST = Comparator
            .comparingLong((StoredEntry stored) -> stored.entry().createdAt())
            .thenComparing(stored -> stored.entry() instanceof Punishment)
            .reversed();
}
