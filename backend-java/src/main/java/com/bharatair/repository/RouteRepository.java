package com.bharatair.repository;

import com.bharatair.entity.RouteEntity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Repository;

/**
 * Pure JDBC repository for reading route metadata from the `routes` table.
 */
@Repository
public class RouteRepository extends AbstractJdbcRepository<RouteEntity, Long> {

    public RouteRepository(DataSource dataSource) {
        super(dataSource);
    }

    @Override
    public Optional<RouteEntity> findById(Long routeId) {
        if (routeId == null) {
            return Optional.empty();
        }
        return queryOne(
                """
                SELECT route_id, route_code, origin_code, origin_airport,
                       destination_code, destination_airport
                FROM routes
                WHERE route_id = ?
                """,
                routeId
        );
    }

    @Override
    public List<RouteEntity> findAll() {
        return findAllOrdered();
    }

    @Override
    public long count() {
        return queryCount("routes");
    }

    public List<RouteEntity> findAllOrdered() {
        return queryList(
                """
                SELECT route_id, route_code, origin_code, origin_airport,
                       destination_code, destination_airport
                FROM routes
                ORDER BY origin_code, destination_code
                """
        );
    }

    public Optional<RouteEntity> findByRouteCode(String routeCode) {
        return queryOne(
                """
                SELECT route_id, route_code, origin_code, origin_airport,
                       destination_code, destination_airport
                FROM routes
                WHERE route_code = ?
                """,
                routeCode
        );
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
}
