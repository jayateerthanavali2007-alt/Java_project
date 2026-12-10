package com.bharatair.repository;

import com.bharatair.entity.RouteEntity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository for reading route metadata from the `routes` table.
 */
@Repository
public class RouteRepository {

    private final JdbcTemplate jdbcTemplate;

    public RouteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<RouteEntity> findAllOrdered() {
        return jdbcTemplate.query(
                """
                SELECT route_id, route_code, origin_code, origin_airport,
                       destination_code, destination_airport
                FROM routes
                ORDER BY origin_code, destination_code
                """,
                this::mapRoute
        );
    }

    public Optional<RouteEntity> findByRouteCode(String routeCode) {
        List<RouteEntity> rows = jdbcTemplate.query(
                """
                SELECT route_id, route_code, origin_code, origin_airport,
                       destination_code, destination_airport
                FROM routes
                WHERE route_code = ?
                """,
                this::mapRoute,
                routeCode
        );
        return rows.stream().findFirst();
    }

    private RouteEntity mapRoute(ResultSet rs, int rowNum) throws SQLException {
        return new RouteEntity(
                rs.getLong("route_id"),
                rs.getString("route_code"),
                rs.getString("origin_code"),
                rs.getString("origin_airport"),
                rs.getString("destination_code"),
                rs.getString("destination_airport")
        );
    }
}
