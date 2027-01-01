package io.github.theonx.rooklogs.database;

public enum DatabaseType {
    SQLITE("SQLite", 0, Dialect.SQLITE),
    MARIADB("MariaDB", 3306, Dialect.MYSQL),
    MYSQL("MySQL", 3306, Dialect.MYSQL),
    POSTGRESQL("PostgreSQL", 5432, Dialect.POSTGRESQL);

    private final String label;
    private final int port;
    private final Dialect dialect;

    DatabaseType(String label, int port, Dialect dialect) {
        this.label = label;
        this.port = port;
        this.dialect = dialect;
    }

    public String label() {
        return label;
    }

    public int port() {
        return port;
    }

    public Dialect dialect() {
        return dialect;
    }
}
