package io.github.theonx.rooklogs.database;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.mariadb.jdbc.MariaDbDataSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

public final class Connections {

    private static final int CONNECT_SECONDS = 10;
    private static final int ANSWER_SECONDS = 60;
    private static final int SQLITE_BUSY_MILLIS = 5_000;

    private final DatabaseConfig config;
    private final @Nullable Path sqliteFile;

    public Connections(DatabaseConfig config, @Nullable Path sqliteFile) {
        this.config = config;
        this.sqliteFile = sqliteFile;
    }

    public DatabaseConfig config() {
        return config;
    }

    public Dialect dialect() {
        return config.type().dialect();
    }

    public Connection open() throws SQLException {
        Connection connection = connect();
        if (config.type() == DatabaseType.SQLITE) {
            return connection;
        }
        try {
            connection.setNetworkTimeout(Runnable::run, ANSWER_SECONDS * 1_000);
        } catch (SQLException failure) {
            connection.close();
            throw failure;
        }
        return connection;
    }

    // a database that is still starting can take a connection and never answer
    private Connection connect() throws SQLException {
        return switch (config.type()) {
            case SQLITE -> sqlite().getConnection();
            case MARIADB -> mariadb().getConnection(config.username(), config.password());
            case MYSQL -> MySql.source(config, CONNECT_SECONDS)
                    .getConnection(config.username(), config.password());
            case POSTGRESQL -> postgresql().getConnection(config.username(), config.password());
        };
    }

    private DataSource sqlite() {
        SQLiteConfig sqlite = new SQLiteConfig();
        sqlite.setJournalMode(SQLiteConfig.JournalMode.WAL);
        sqlite.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        sqlite.setBusyTimeout(SQLITE_BUSY_MILLIS);
        SQLiteDataSource source = new SQLiteDataSource(sqlite);
        source.setUrl("jdbc:sqlite:" + sqliteFile);
        return source;
    }

    private DataSource mariadb() throws SQLException {
        return new MariaDbDataSource("jdbc:mariadb://" + address() + "/" + config.database()
                + "?connectTimeout=" + CONNECT_SECONDS * 1_000
                + "&socketTimeout=" + CONNECT_SECONDS * 1_000
                + "&sslMode=" + (config.tls() ? "trust" : "disable"));
    }

    private DataSource postgresql() {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setServerNames(new String[] {config.host()});
        source.setPortNumbers(new int[] {config.port()});
        source.setDatabaseName(config.database());
        source.setConnectTimeout(CONNECT_SECONDS);
        source.setSocketTimeout(CONNECT_SECONDS);
        source.setSslMode(config.tls() ? "require" : "prefer");
        source.setReWriteBatchedInserts(true);
        source.setApplicationName("RookLogs");
        return source;
    }

    private String address() {
        String host = config.host();
        return (host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host) + ":" + config.port();
    }

    // a class of its own, so that Paper's driver is only loaded where it is used
    private static final class MySql {

        static DataSource source(DatabaseConfig config, int connectSeconds) throws SQLException {
            Properties properties = new Properties();
            properties.setProperty("connectTimeout", Integer.toString(connectSeconds * 1_000));
            properties.setProperty("socketTimeout", Integer.toString(connectSeconds * 1_000));
            properties.setProperty("rewriteBatchedStatements", "true");
            properties.setProperty("sslMode", config.tls() ? "REQUIRED" : "PREFERRED");
            properties.setProperty("allowPublicKeyRetrieval", Boolean.toString(!config.tls()));
            com.mysql.cj.jdbc.MysqlDataSource source = new com.mysql.cj.jdbc.MysqlDataSource();
            source.initializeProperties(properties);
            source.setServerName(config.host());
            source.setPort(config.port());
            source.setDatabaseName(config.database());
            return source;
        }
    }
}
