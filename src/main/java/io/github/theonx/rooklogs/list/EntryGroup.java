package io.github.theonx.rooklogs.list;

import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.entry.Flag;

/** One line of the list. */
public record EntryGroup(StoredEntry newest, int count, boolean isAlerted) {

    static EntryGroup of(StoredEntry stored) {
        return stored.entry() instanceof Flag flag
                ? new EntryGroup(stored, flag.count(), flag.alerted())
                : new EntryGroup(stored, 1, true);
    }

    EntryGroup and(Flag older) {
        return new EntryGroup(newest, count + older.count(), isAlerted || older.alerted());
    }

    long time() {
        return newest.entry().createdAt();
    }
}
