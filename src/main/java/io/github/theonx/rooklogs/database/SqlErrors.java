package io.github.theonx.rooklogs.database;

import java.sql.SQLException;
import java.util.Set;
import java.util.function.Predicate;
import org.sqlite.SQLiteException;

public final class SqlErrors {

    private static final int MYSQL_INCORRECT_TEXT = 1366;
    private static final int MYSQL_LOCK_TIMEOUT = 1205;
    private static final Set<Integer> SQLITE_BAD_DATA = Set.of(18, 19, 20);
    private static final Set<Integer> SQLITE_BUSY = Set.of(5, 6);
    private static final int SQLITE_PRIMARY_CODE = 0xFF;

    private SqlErrors() {}

    public static boolean isBadData(SQLException error) {
        return any(error, each -> hasState(each, "22", "23")
                || each.getErrorCode() == MYSQL_INCORRECT_TEXT
                || isSqlite(each, SQLITE_BAD_DATA));
    }

    public static boolean isConflict(SQLException error) {
        return any(error, each -> hasState(each, "40")
                || each.getErrorCode() == MYSQL_LOCK_TIMEOUT
                || isSqlite(each, SQLITE_BUSY));
    }

    // a batch has the error of its row behind its own
    private static boolean any(SQLException error, Predicate<SQLException> matches) {
        for (Throwable each : error) {
            if (each instanceof SQLException sql && matches.test(sql)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasState(SQLException error, String... classes) {
        String state = error.getSQLState();
        return state != null && Set.of(classes).contains(state.substring(0, Math.min(2, state.length())));
    }

    private static boolean isSqlite(SQLException error, Set<Integer> codes) {
        return error instanceof SQLiteException sqlite
                && codes.contains(sqlite.getResultCode().code & SQLITE_PRIMARY_CODE);
    }
}
