package com.lms.exam.util;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Shared JDBC date/time conversion helpers.
 */
public final class JdbcValueUtils {

    private JdbcValueUtils() {
    }

    public static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    public static Instant toInstant(ResultSet rs, String column) throws SQLException {
        return toInstant(rs.getTimestamp(column));
    }

    public static LocalDate toLocalDate(ResultSet rs, String column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }

    public static Date toSqlDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }
}
