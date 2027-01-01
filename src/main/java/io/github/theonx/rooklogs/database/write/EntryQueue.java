package io.github.theonx.rooklogs.database.write;

import io.github.theonx.rooklogs.entry.Check;
import io.github.theonx.rooklogs.entry.Entry;
import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.function.Predicate;

public final class EntryQueue {

    private record Same(Side side, UUID player, Check check, Flag.Kind kind, String reason) {}

    private record Open(Flag flag, long closesAt) {}

    private final int maxFlags;
    private final int maxPunishments;
    private final Map<Same, Open> open = new LinkedHashMap<>();
    private final Queue<Flag> flags = new ArrayDeque<>();
    private final Queue<Punishment> punishments = new ArrayDeque<>();
    private boolean closed;
    private long dropped;

    public EntryQueue(int maxFlags, int maxPunishments) {
        this.maxFlags = maxFlags;
        this.maxPunishments = maxPunishments;
    }

    public synchronized void add(Flag flag, long combineMillis) {
        Same same = new Same(flag.side(), flag.player(), flag.check(), flag.kind(), flag.reason());
        Open before = open.get(same);
        if (before != null && flag.createdAt() < before.closesAt()) {
            open.put(same, new Open(before.flag().and(flag), before.closesAt()));
            return;
        }
        if (before != null) {
            open.remove(same);
            flags.add(before.flag());
        }
        if (closed || flags.size() + open.size() >= maxFlags) {
            dropped++;
            return;
        }
        open.put(same, new Open(flag, flag.createdAt() + combineMillis));
    }

    public synchronized void add(Punishment punishment) {
        close(open -> open.flag().player().equals(punishment.player()));
        if (closed || punishments.size() >= maxPunishments) {
            dropped++;
            return;
        }
        punishments.add(punishment);
    }

    public synchronized List<Entry> take(int max, long now) {
        close(open -> closed || open.closesAt() <= now || open.flag().createdAt() > now);
        List<Entry> taken = new ArrayList<>();
        while (taken.size() < max && !punishments.isEmpty()) {
            taken.add(punishments.remove());
        }
        while (taken.size() < max && !flags.isEmpty()) {
            taken.add(flags.remove());
        }
        return taken;
    }

    private void close(Predicate<Open> which) {
        for (Iterator<Open> each = open.values().iterator(); each.hasNext(); ) {
            Open next = each.next();
            if (which.test(next)) {
                each.remove();
                flags.add(next.flag());
            }
        }
    }

    public synchronized void close() {
        closed = true;
    }

    public synchronized int size() {
        return open.size() + flags.size() + punishments.size();
    }

    public synchronized long dropped() {
        return dropped;
    }
}
