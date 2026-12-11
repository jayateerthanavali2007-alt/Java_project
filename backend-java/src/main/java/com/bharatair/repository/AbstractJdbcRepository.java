package com.bharatair.repository;

import com.bharatair.exception.JdbcDatabaseException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Abstract base JDBC repository providing explicit {@link Connection}, {@link PreparedStatement},
 * {@link ResultSet}, and {@link Statement} lifecycle handling with try-with-resources.
 *
 * @param <T>  Entity type managed by the concrete repository
 * @param <ID> Primary key type
 */
public abstract class AbstractJdbcRepository<T, ID> implements JdbcRepository<T, ID> {

    protected final DataSource dataSource;

    protected AbstractJdbcRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Subclasses implement entity mapping for their primary table.
     */
    protected abstract T mapRow(ResultSet rs, int rowNum) throws SQLException;

    protected Connection openConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public DatabaseMetadataInfo inspectDatabaseMetadata() {
        try (Connection conn = openConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String url = meta.getURL();
            return new DatabaseMetadataInfo(
                    meta.getDatabaseProductName(),
                    meta.getDatabaseProductVersion(),
                    meta.getDriverName(),
                    meta.getDriverVersion(),
                    sanitizeJdbcUrl(url)
            );
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("Failed to read JDBC database metadata", ex);
        }
    }

    protected List<T> queryList(String sql, Object... params) {
        return queryList(sql, this::mapRow, params);
    }

    protected <R> List<R> queryList(String sql, JdbcRowMapper<R> mapper, Object... params) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<R> results = new ArrayList<>();
                int rowNum = 0;
                while (rs.next()) {
                    results.add(mapper.mapRow(rs, rowNum++));
                }
                return results;
            }
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC query failed: " + ex.getMessage(), ex);
        }
    }

    protected Optional<T> queryOne(String sql, Object... params) {
        return queryOne(sql, this::mapRow, params);
    }

    protected <R> Optional<R> queryOne(String sql, JdbcRowMapper<R> mapper, Object... params) {
        List<R> rows = queryList(sql, mapper, params);
        return rows.stream().findFirst();
    }

    protected int executeUpdate(String sql, Object... params) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParameters(ps, params);
            return ps.executeUpdate();
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC update failed: " + ex.getMessage(), ex);
        }
    }

    protected long executeInsertAndGetKey(String sql, String keyColumn, Object... params) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindParameters(ps, params);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return extractGeneratedKey(keys, keyColumn);
            }
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC insert failed: " + ex.getMessage(), ex);
        }
    }

    protected void executeStatement(String sql) {
        try (Connection conn = openConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC DDL/statement failed: " + ex.getMessage(), ex);
        }
    }

    protected long queryCount(String tableName) {
        String sql = "SELECT COUNT(*) FROM " + tableName;
        return queryOne(sql, (rs, rowNum) -> rs.getLong(1)).orElse(0L);
    }

    protected static void bindParameters(PreparedStatement ps, Object... params) throws SQLException {
        if (params == null) {
            return;
        }
        for (int i = 0; i < params.length; i++) {
            Object param = params[i];
            int idx = i + 1;
            if (param == null) {
                ps.setNull(idx, Types.VARCHAR);
            } else if (param instanceof LocalDate date) {
                ps.setDate(idx, Date.valueOf(date));
            } else if (param instanceof LocalDateTime dateTime) {
                ps.setTimestamp(idx, Timestamp.valueOf(dateTime));
            } else if (param instanceof Boolean flag) {
                ps.setInt(idx, flag ? 1 : 0);
            } else if (param instanceof Integer num) {
                ps.setInt(idx, num);
            } else if (param instanceof Long num) {
                ps.setLong(idx, num);
            } else if (param instanceof Double num) {
                ps.setDouble(idx, num);
            } else {
                ps.setObject(idx, param);
            }
        }
    }

    protected static Double getNullableDouble(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val == null ? null : ((Number) val).doubleValue();
    }

    protected static Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val == null ? null : ((Number) val).intValue();
    }

    protected static Long getNullableLong(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val == null ? null : ((Number) val).longValue();
    }

    protected static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts != null ? ts.toLocalDateTime() : null;
    }

    private static long extractGeneratedKey(ResultSet keys, String keyColumn) throws SQLException {
        if (keys == null || !keys.next()) {
            throw new IllegalStateException("Failed to retrieve generated key for column " + keyColumn);
        }
        int colCount = keys.getMetaData().getColumnCount();
        for (int i = 1; i <= colCount; i++) {
            String label = keys.getMetaData().getColumnLabel(i);
            if (keyColumn.equalsIgnoreCase(label)) {
                return keys.getLong(i);
            }
        }
        return keys.getLong(1);
    }

    private static String sanitizeJdbcUrl(String url) {
        if (url == null) {
            return "";
        }
        int qIdx = url.indexOf('?');
        return qIdx > 0 ? url.substring(0, qIdx) : url;
    }

    public record DatabaseMetadataInfo(
            String productName,
            String productVersion,
            String driverName,
            String driverVersion,
            String sanitizedUrl
    ) {
    }
}
