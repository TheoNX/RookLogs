package io.github.theonx.rooklogs.database;

import io.github.theonx.rooklogs.config.DatabaseConfig;
import java.sql.SQLException;
import java.util.regex.Pattern;

public final class Failure {

    // MariaDB's driver starts with the number of the connection, another one at each try
    private static final Pattern CONNECTION_NUMBER = Pattern.compile("^\\(conn=-?\\d+\\) ");
    private static final String REFUSED = "08004";
    private static final String NO_LOGIN = "28";
    private static final String NO_CONNECTION = "08";
    private static final String NO_DATABASE = "3D000";
    private static final int MYSQL_NO_DATABASE = 1049;
    private static final int MYSQL_NO_RIGHT = 1044;

    private Failure() {}

    public static String reason(DatabaseConfig config, Throwable failure) {
        return failure instanceof SQLException error ? reason(config, error) : failure.toString();
    }

    private static String reason(DatabaseConfig config, SQLException failure) {
        String state = failure.getSQLState() == null ? "" : failure.getSQLState();
        int code = failure.getErrorCode();
        if (state.startsWith(NO_LOGIN)) {
            return "the login of \"" + config.username() + "\" was refused";
        }
        if (state.equals(NO_DATABASE) || code == MYSQL_NO_DATABASE) {
            return "the database \"" + config.database() + "\" does not exist";
        }
        if (code == MYSQL_NO_RIGHT) {
            return "\"" + config.username() + "\" may not use the database \"" + config.database() + "\"";
        }
        if (state.equals(REFUSED)) {
            return "the server refused the connection (" + message(failure) + ")";
        }
        if (state.startsWith(NO_CONNECTION)) {
            return "the server is not reachable" + (config.tls() ? " with TLS" : "") + " (" + message(failure) + ")";
        }
        return message(failure);
    }

    private static String message(Throwable failure) {
        String message = failure.getMessage() == null ? failure.toString() : failure.getMessage();
        String line = message.lines().map(String::strip).filter(each -> !each.isEmpty()).findFirst().orElse("");
        return CONNECTION_NUMBER.matcher(line).replaceFirst("");
    }
}
