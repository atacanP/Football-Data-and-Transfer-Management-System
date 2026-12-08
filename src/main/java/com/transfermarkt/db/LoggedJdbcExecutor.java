package com.transfermarkt.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Central SQL execution wrapper around {@link JdbcTemplate} that logs every
 * business-table query (SELECT, INSERT, UPDATE, DELETE) into {@code sql_query_log}.
 */
@Service
public class LoggedJdbcExecutor {

    private static final Logger log = LoggerFactory.getLogger(LoggedJdbcExecutor.class);

    private static final String INSERT_LOG_SQL =
            "INSERT INTO sql_query_log (executed_query, execution_timestamp, operation_type, execution_status) " +
            "VALUES (?, CURRENT_TIMESTAMP, ?, ?)";

    private final JdbcTemplate jdbcTemplate;

    public LoggedJdbcExecutor(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Executes a SELECT query returning a list of mapped rows and records it in {@code sql_query_log}.
     */
    public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
        String status = "SUCCESS";
        try {
            return jdbcTemplate.query(sql, rowMapper, args);
        } catch (DataAccessException ex) {
            status = "FAILED";
            throw ex;
        } finally {
            recordLog(sql, "SELECT", status, args);
        }
    }

    /**
     * Executes a scalar SELECT query and records it in {@code sql_query_log}.
     */
    public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
        String status = "SUCCESS";
        try {
            return jdbcTemplate.queryForObject(sql, requiredType, args);
        } catch (DataAccessException ex) {
            status = "FAILED";
            throw ex;
        } finally {
            recordLog(sql, "SELECT", status, args);
        }
    }

    /**
     * Executes an INSERT, UPDATE, or DELETE statement and records it in {@code sql_query_log}.
     */
    public int update(String sql, Object... args) {
        String operationType = detectWriteOperation(sql);
        String status = "SUCCESS";
        try {
            return jdbcTemplate.update(sql, args);
        } catch (DataAccessException ex) {
            status = "FAILED";
            throw ex;
        } finally {
            recordLog(sql, operationType, status, args);
        }
    }

    /**
     * Executes a read query without inserting a log entry.
     * Used exclusively for reading {@code sql_query_log} to prevent infinite logging loops.
     */
    public <T> List<T> queryUnlogged(String sql, RowMapper<T> rowMapper, Object... args) {
        return jdbcTemplate.query(sql, rowMapper, args);
    }

    /**
     * Executes a scalar read query without inserting a log entry.
     * Used exclusively for counting {@code sql_query_log} rows to prevent infinite logging loops.
     */
    public <T> T queryForObjectUnlogged(String sql, Class<T> requiredType, Object... args) {
        return jdbcTemplate.queryForObject(sql, requiredType, args);
    }

    private void recordLog(String sql, String operationType, String status, Object... args) {
        if (isAuditLogQuery(sql)) {
            return;
        }
        String formattedQuery = formatExecutedQuery(sql, args);
        try {
            jdbcTemplate.update(INSERT_LOG_SQL, formattedQuery, operationType, status);
        } catch (DataAccessException logEx) {
            // Never mask the primary business query exception if audit logging itself fails
            log.warn("Failed to write entry to sql_query_log for operation {}: {}", operationType, logEx.getMessage());
        }
    }

    private boolean isAuditLogQuery(String sql) {
        if (sql == null) {
            return false;
        }
        return sql.toLowerCase(Locale.ROOT).contains("sql_query_log");
    }

    private String detectWriteOperation(String sql) {
        if (sql == null) {
            return "UNKNOWN";
        }
        String normalized = sql.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("INSERT")) {
            return "INSERT";
        }
        if (normalized.startsWith("UPDATE")) {
            return "UPDATE";
        }
        if (normalized.startsWith("DELETE")) {
            return "DELETE";
        }
        return "WRITE";
    }

    private String formatExecutedQuery(String sql, Object... args) {
        String compactSql = sql.replaceAll("\\s+", " ").trim();
        if (args == null || args.length == 0) {
            return compactSql;
        }
        return compactSql + " /* params: " + Arrays.toString(args) + " */";
    }
}
