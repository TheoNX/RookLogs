package io.github.theonx.rooklogs.config;

import io.github.theonx.rooklogs.database.DatabaseType;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public record DatabaseConfig(
        DatabaseType type, String host, int port, String database, String username, String password, boolean tls) {

    private static final int MAX_PORT = 65_535;

    public static DatabaseConfig sqlite() {
        return new DatabaseConfig(DatabaseType.SQLITE, "", 0, "", "", "", false);
    }

    static DatabaseConfig read(Section section) throws InvalidConfigException {
        DatabaseType type = type(section);
        if (type == DatabaseType.SQLITE) {
            return sqlite();
        }
        int port = section.number("port", 0, MAX_PORT);
        return new DatabaseConfig(
                type,
                section.requiredText("host"),
                port == 0 ? type.port() : port,
                section.requiredText("database"),
                section.requiredText("username"),
                section.text("password"),
                section.isOn("require-tls"));
    }

    private static DatabaseType type(Section section) throws InvalidConfigException {
        String name = section.text("type").strip();
        for (DatabaseType type : DatabaseType.values()) {
            if (type.name().equalsIgnoreCase(name)) {
                return type;
            }
        }
        String known = Arrays.stream(DatabaseType.values())
                .map(type -> type.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(", "));
        throw section.invalid("type", "is \"" + name + "\", it has to be one of " + known);
    }

    public String place() {
        return type == DatabaseType.SQLITE ? "SQLite" : type.label() + " at " + host + ":" + port + "/" + database;
    }

    // the generated one would show the password
    @Override
    public String toString() {
        return place();
    }
}
