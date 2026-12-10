package com.bharatair.repository;

import java.sql.Date;
import java.sql.PreparedStatement;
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
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Batch upsert repository replacing Python import_json.py MySQL ingestion queries.
 */
@Repository
public class ImportRepository {

    private final JdbcTemplate jdbcTemplate;

    public ImportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, Long> fetchRouteIdMap() {
        Map<String, Long> map = new HashMap<>();
        jdbcTemplate.query("SELECT route_code, route_id FROM routes", rs -> {
            map.put(rs.getString("route_code"), rs.getLong("route_id"));
        });
        return map;
    }

    public Map<String, Long> fetchRouteIdsByCodes(Collection<String> routeCodes) {
        if (routeCodes == null || routeCodes.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(routeCodes.size(), "?"));
        Map<String, Long> map = new HashMap<>();
        jdbcTemplate.query(
                "SELECT route_code, route_id FROM routes WHERE route_code IN (" + placeholders + ")",
                ps -> {
                    int idx = 1;
                    for (String code : routeCodes) {
                        ps.setString(idx++, code);
                    }
                },
                rs -> {
                    map.put(rs.getString("route_code"), rs.getLong("route_id"));
                }
        );
        return map;
    }

    public void upsertRoutesBatch(List<RouteUpsertRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(
                """
                INSERT INTO routes
                    (route_code, origin_code, origin_airport, destination_code, destination_airport)
                VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    origin_code = VALUES(origin_code),
                    origin_airport = VALUES(origin_airport),
                    destination_code = VALUES(destination_code),
                    destination_airport = VALUES(destination_airport)
                """,
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        RouteUpsertRow r = rows.get(i);
                        ps.setString(1, r.routeCode());
                        ps.setString(2, r.originCode());
                        ps.setString(3, r.originAirport());
                        ps.setString(4, r.destinationCode());
                        ps.setString(5, r.destinationAirport());
                    }

                    @Override
                    public int getBatchSize() {
                        return rows.size();
                    }
                }
        );
    }

    public void upsertDailyStatsBatch(List<DailyUpsertRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(
                """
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
                """,
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        DailyUpsertRow r = rows.get(i);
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
                    }

                    @Override
                    public int getBatchSize() {
                        return rows.size();
                    }
                }
        );
    }

    public void upsertHighlightsBatch(List<HighlightUpsertRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(
                """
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
                """,
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        HighlightUpsertRow r = rows.get(i);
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
                    }

                    @Override
                    public int getBatchSize() {
                        return rows.size();
                    }
                }
        );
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
