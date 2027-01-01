package io.github.theonx.rooklogs.database.read;

import io.github.theonx.rooklogs.entry.Flag;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

enum Table {
    FLAG("flag", Arrays.stream(Flag.Kind.values()).map(Flag.Kind::stored).toList(), Flag.Kind.FLAG.stored()),
    PUNISHMENT(
            "punishment",
            Arrays.stream(Punishment.Kind.values()).map(Punishment.Kind::stored).toList(),
            Punishment.Kind.OTHER.stored());

    private final String name;
    private final List<String> knownKinds;
    private final String shownForUnknown;

    Table(String name, List<String> knownKinds, String shownForUnknown) {
        this.name = name;
        this.knownKinds = knownKinds;
        this.shownForUnknown = shownForUnknown;
    }

    String of(Side side) {
        return "rooklogs_" + side.table() + "_" + name;
    }

    // a newer RookLogs may have stored a kind that is not known here
    void addKinds(Conditions conditions, Set<String> kinds) {
        if (kinds.contains(shownForUnknown)) {
            List<String> hidden = knownKinds.stream().filter(kind -> !kinds.contains(kind)).toList();
            conditions.addNoneOf("e.kind", hidden);
        } else {
            conditions.addAnyOf("e.kind", kinds);
        }
    }
}
