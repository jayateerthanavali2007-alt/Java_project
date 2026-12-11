package com.bharatair.repository;

import com.bharatair.entity.RouteEntity;
import com.bharatair.exception.JdbcDatabaseException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Repository;

/**
 * Pure JDBC batch upsert repository using explicit {@link Connection} transactions
 * (`setAutoCommit(false)` / `commit()` / `rollback()`) and {@link PreparedStatement#addBatch()}.
 */
@Repository
public class ImportRepository extends AbstractJdbcRepository<RouteEntity, Long> {

    public ImportRepository(DataSource dataSource) {
        super(dataSource);
    }

    @Override
    public Optional<RouteEntity> findById(Long routeId) {
        if (routeId == null) {
            return Optional.empty();
        }
        return queryOne(
                "SELECT route_id, route_code, origin_code, origin_airport, destination_code, destination_airport FROM routes WHERE route_id = ?",
                routeId
        );
    }

    @Override
    public List<RouteEntity> findAll() {
        return queryList(
                "SELECT route_id, route_code, origin_code, origin_airport, destination_code, destination_airport FROM routes ORDER BY route_code"
        );
    }

    @Override
    public long count() {
        return queryCount("routes");
    }

    public Map<String, Long> fetchRouteIdMap() {
        Map<String, Long> map = new HashMap<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT route_code, route_id FROM routes");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("route_code"), rs.getLong("route_id"));
            }
            return map;
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("Failed to fetch route ID map: " + ex.getMessage(), ex);
        }
    }

    public Map<String, Long> fetchRouteIdsByCodes(Collection<String> routeCodes) {
        if (routeCodes == null || routeCodes.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(routeCodes.size(), "?"));
        String sql = "SELECT route_code, route_id FROM routes WHERE route_code IN (" + placeholders + ")";
        Map<String, Long> map = new HashMap<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            for (String code : routeCodes) {
                ps.setString(idx++, code);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString("route_code"), rs.getLong("route_id"));
                }
            }
            return map;
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("Failed to fetch route IDs by codes: " + ex.getMessage(), ex);
        }
    }

    public void upsertRoutesBatch(List<RouteUpsertRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO routes
                    (route_code, origin_code, origin_airport, destination_code, destination_airport)
                VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    origin_code = VALUES(origin_code),
                    origin_airport = VALUES(origin_airport),
                    destination_code = VALUES(destination_code),
                    destination_airport = VALUES(destination_airport)
                """;
        executeBatchInTransaction(sql, ps -> {
            for (RouteUpsertRow r : rows) {
                ps.setString(1, r.routeCode());
                ps.setString(2, r.originCode());
                ps.setString(3, r.originAirport());
                ps.setString(4, r.destinationCode());
                ps.setString(5, r.destinationAirport());
                ps.addBatch();
            }
        });
    }

    public void upsertDailyStatsBatch(List<DailyUpsertRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO daily_fare_stats
                    (route_id, departure_date, flight_count, mean_inr,
                     median_inr, mode_inr, std_dev_inr, variance_inr,
                     iqr_inr, min_inr, max_inr)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    flight_count = VALUES(flight_count),
                    mean_inr = VALUES(mean_inr),
                    median_inr = VALUES(median_inr),
                    mode_inr = VALUES(mode_inr),
                    std_dev_inr = VALUES(std_dev_inr),
                    variance_inr = VALUES(variance_inr),
                    iqr_inr = VALUES(iqr_inr),
                    min_inr = VALUES(min_inr),
                    max_inr = VALUES(max_inr)
                """;
        executeBatchInTransaction(sql, ps -> {
            for (DailyUpsertRow r : rows) {
                ps.setLong(1, r.routeId());
                ps.setDate(2, Date.valueOf(r.departureDate()));
                ps.setInt(3, r.flightCount());
                setNullableDouble(ps, 4, r.meanInr());
                setNullableDouble(ps, 5, r.medianInr());
                setNullableInt(ps, 6, r.modeInr());
                setNullableDouble(ps, 7, r.stdDevInr());
                setNullableDouble(ps, 8, r.varianceInr());
                setNullableDouble(ps, 9, r.iqrInr());
                setNullableInt(ps, 10, r.minInr());
                setNullableInt(ps, 11, r.maxInr());
                ps.addBatch();
            }
        });
    }

    public void upsertHighlightsBatch(List<HighlightUpsertRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO flight_highlights
                    (route_id, departure_date, highlight_type, airline,
                     flight_number, aircraft_model, from_airport,
                     to_airport, fare_inr, co2_kg, departure_time,
                     arrival_time, duration_min)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    airline = VALUES(airline),
                    flight_number = VALUES(flight_number),
                    aircraft_model = VALUES(aircraft_model),
                    from_airport = VALUES(from_airport),
                    to_airport = VALUES(to_airport),
                    fare_inr = VALUES(fare_inr),
                    co2_kg = VALUES(co2_kg),
                    departure_time = VALUES(departure_time),
                    arrival_time = VALUES(arrival_time),
                    duration_min = VALUES(duration_min)
                """;
        executeBatchInTransaction(sql, ps -> {
            for (HighlightUpsertRow r : rows) {
                ps.setLong(1, r.routeId());
                ps.setDate(2, Date.valueOf(r.departureDate()));
                ps.setString(3, r.highlightType());
                ps.setString(4, r.airline());
                ps.setString(5, r.flightNumber());
                ps.setString(6, r.aircraftModel());
                ps.setString(7, r.fromAirport());
                ps.setString(8, r.toAirport());
                ps.setInt(9, r.fareInr());
                setNullableInt(ps, 10, r.co2Kg());
                if (r.departureTime() != null) {
                    ps.setTimestamp(11, Timestamp.valueOf(r.departureTime()));
                } else {
                    ps.setNull(11, Types.TIMESTAMP);
                }
                if (r.arrivalTime() != null) {
                    ps.setTimestamp(12, Timestamp.valueOf(r.arrivalTime()));
                } else {
                    ps.setNull(12, Types.TIMESTAMP);
                }
                ps.setInt(13, r.durationMin());
                ps.addBatch();
            }
        });
    }

    @Override
    protected RouteEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new RouteEntity(
                rs.getLong("route_id"),
                rs.getString("route_code"),
                rs.getString("origin_code"),
                rs.getString("origin_airport"),
                rs.getString("destination_code"),
                rs.getString("destination_airport")
        );
    }

    private void executeBatchInTransaction(String sql, BatchStatementPopulator populator) {
        try (Connection conn = openConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                populator.populate(ps);
                ps.executeBatch();
                conn.commit();
            } catch (SQLException ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                    // ignore reset error on close
                }
            }
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC batch upsert failed: " + ex.getMessage(), ex);
        }
    }

    @FunctionalInterface
    private interface BatchStatementPopulator {
        void populate(PreparedStatement ps) throws SQLException;
    }

    private static void setNullableDouble(PreparedStatement ps, int idx, Double val) throws SQLException {
        if (val != null) {
            ps.setDouble(idx, val);
        } else {
            ps.setNull(idx, Types.DECIMAL);
        }
    }

    private static void setNullableInt(PreparedStatement ps, int idx, Integer val) throws SQLException {
        if (val != null) {
            ps.setInt(idx, val);
        } else {
            ps.setNull(idx, Types.INTEGER);
        }
    }

    public record RouteUpsertRow(
            String routeCode,
            String originCode,
            String originAirport,
            String destinationCode,
            String destinationAirport
    ) {
    }

    public record DailyUpsertRow(
            long routeId,
            LocalDate departureDate,
            int flightCount,
            Double meanInr,
            Double medianInr,
            Integer modeInr,
            Double stdDevInr,
            Double varianceInr,
            Double iqrInr,
            Integer minInr,
            Integer maxInr
    ) {
    }

    public record HighlightUpsertRow(
            long routeId,
            LocalDate departureDate,
            String highlightType,
            String airline,
            String flightNumber,
            String aircraftModel,
            String fromAirport,
            String toAirport,
            int fareInr,
            Integer co2Kg,
            LocalDateTime departureTime,
            LocalDateTime arrivalTime,
            int durationMin
    ) {
    }
}
