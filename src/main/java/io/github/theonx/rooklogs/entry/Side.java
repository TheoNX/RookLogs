package io.github.theonx.rooklogs.entry;

public enum Side {
    ROOK("rook"),
    POLAR("polar");

    private final String table;

    Side(String table) {
        this.table = table;
    }

    public String table() {
        return table;
    }
}
