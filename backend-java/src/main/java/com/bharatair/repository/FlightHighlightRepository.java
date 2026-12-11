package com.bharatair.repository;

import com.bharatair.entity.FlightHighlightEntity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Repository;

/**
 * Pure JDBC repository for reading cheapest and highest flight records from `flight_highlights`.
 */
@Repository
public class FlightHighlightRepository extends AbstractJdbcRepository<FlightHighlightEntity, Long> {

    public FlightHighlightRepository(DataSource dataSource) {
        super(dataSource);
    }

    @Override
    public Optional<FlightHighlightEntity> findById(Long highlightId) {
        if (highlightId == null) {
            return Optional.empty();
        }
        return queryOne(
                """
                SELECT highlight_id, route_id, departure_date, highlight_type,
                       airline, flight_number, aircraft_model, from_airport, to_airport,
                       fare_inr, co2_kg, departure_time, arrival_time, duration_min
                FROM flight_highlights
                WHERE highlight_id = ?
                """,
                highlightId
        );
    }

    @Override
    public List<FlightHighlightEntity> findAll() {
        return queryList(
                """
                SELECT highlight_id, route_id, departure_date, highlight_type,
                       airline, flight_number, aircraft_model, from_airport, to_airport,
                       fare_inr, co2_kg, departure_time, arrival_time, duration_min
                FROM flight_highlights
                ORDER BY departure_date, route_id, highlight_type
                """
        );
    }

    @Override
    public long count() {
        return queryCount("flight_highlights");
    }

    public List<FlightHighlightEntity> findByRouteIdOrdered(long routeId) {
        return queryList(
                """
                SELECT highlight_id, route_id, departure_date, highlight_type,
                       airline, flight_number, aircraft_model, from_airport, to_airport,
                       fare_inr, co2_kg, departure_time, arrival_time, duration_min
                FROM flight_highlights
                WHERE route_id = ?
                ORDER BY departure_date, highlight_type
                """,
                routeId
        );
    }

    public List<FlightHighlightEntity> findByRouteIdOrderedByFare(long routeId) {
        return queryList(
                """
                SELECT highlight_id, route_id, departure_date, highlight_type,
                       airline, flight_number, aircraft_model, from_airport, to_airport,
                       fare_inr, co2_kg, departure_time, arrival_time, duration_min
                FROM flight_highlights
                WHERE route_id = ?
                ORDER BY fare_inr ASC, departure_date ASC
                """,
                routeId
        );
    }

    @Override
    protected FlightHighlightEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp depTs = rs.getTimestamp("departure_time");
        Timestamp arrTs = rs.getTimestamp("arrival_time");
        Object co2Obj = rs.getObject("co2_kg");
        Object durObj = rs.getObject("duration_min");
        return new FlightHighlightEntity(
                rs.getLong("highlight_id"),
                rs.getLong("route_id"),
                rs.getDate("departure_date").toLocalDate(),
                rs.getString("highlight_type"),
                rs.getString("airline"),
                rs.getString("flight_number"),
                rs.getString("aircraft_model"),
                rs.getString("from_airport"),
                rs.getString("to_airport"),
                rs.getDouble("fare_inr"),
                co2Obj != null ? ((Number) co2Obj).doubleValue() : null,
                depTs != null ? depTs.toLocalDateTime() : null,
                arrTs != null ? arrTs.toLocalDateTime() : null,
                durObj != null ? ((Number) durObj).intValue() : 0
        );
    }
}
