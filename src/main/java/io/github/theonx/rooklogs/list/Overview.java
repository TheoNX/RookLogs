package io.github.theonx.rooklogs.list;

import io.github.theonx.rooklogs.database.read.CheckCount;
import io.github.theonx.rooklogs.database.read.StoredEntry;
import io.github.theonx.rooklogs.database.read.StoredPlayer;
import io.github.theonx.rooklogs.entry.Side;
import java.util.List;

public record Overview(StoredPlayer player, List<StoredEntry> punishments, List<SideCheck> checks) {

    public record SideCheck(Side side, CheckCount count) {}
}
