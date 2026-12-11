package com.bharatair.repository;

import com.bharatair.dto.FareDtos.FareSearchItem;
import com.bharatair.dto.FareDtos.LatestFareItem;
import com.bharatair.dto.FareDtos.RouteComparisonItem;
import com.bharatair.entity.DailyFareStatEntity;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Repository;

/**
 * Pure JDBC repository for reading daily fare statistics, index basket observations, and comparisons.
 */
@Repository
public class FareStatsRepository extends AbstractJdbcRepository<DailyFareStatEntity, Long> {

    public FareStatsRepository(DataSource dataSource) {
        super(dataSource);
    }

    @Override
    public Optional<DailyFareStatEntity> findById(Long dailyId) {
        if (dailyId == null) {
            return Optional.empty();
        }
        return queryOne(
                """
                SELECT daily_id, route_id, departure_date, flight_count,
                       mean_inr, median_inr, mode_inr, std_dev_inr,
                       variance_inr, iqr_inr, min_inr, max_inr
                FROM daily_fare_stats
                WHERE daily_id = ?
                """,
                dailyId
        );
    }

    @Override
    public List<DailyFareStatEntity> findAll() {
        return queryList(
                """
                SELECT daily_id, route_id, departure_date, flight_count,
                       mean_inr, median_inr, mode_inr, std_dev_inr,
                       variance_inr, iqr_inr, min_inr, max_inr
                FROM daily_fare_stats
                ORDER BY departure_date, route_id
                """
        );
    }

    @Override
    public long count() {
        return queryCount("daily_fare_stats");
    }

    public List<DailyFareStatEntity> findByRouteIdOrdered(long routeId) {
        return queryList(
                """
                SELECT daily_id, route_id, departure_date, flight_count,
                       mean_inr, median_inr, mode_inr, std_dev_inr,
                       variance_inr, iqr_inr, min_inr, max_inr
                FROM daily_fare_stats
                WHERE route_id = ?
                ORDER BY departure_date
                """,
                routeId
        );
    }

    public Optional<LocalDate> findLatestDepartureDate() {
        return queryOne(
                "SELECT MAX(departure_date) FROM daily_fare_stats",
                (rs, rowNum) -> {
                    Date d = rs.getDate(1);
                    return d != null ? d.toLocalDate() : null;
                }
        );
    }

    public List<LatestFareItem> findLatestFaresByDate(LocalDate departureDate) {
        return queryList(
                """
                SELECT r.route_code, r.origin_code, r.destination_code,
                       d.departure_date, d.flight_count, d.mean_inr, d.median_inr,
                       d.mode_inr, d.min_inr, d.max_inr
                FROM daily_fare_stats d
                JOIN routes r ON r.route_id = d.route_id
                WHERE d.departure_date = ?
                ORDER BY r.route_code
                """,
                (rs, rowNum) -> new LatestFareItem(
                        rs.getString("route_code"),
                        rs.getString("origin_code"),
                        rs.getString("destination_code"),
                        rs.getDate("departure_date").toLocalDate(),
                        rs.getInt("flight_count"),
                        getNullableDouble(rs, "mean_inr"),
                        getNullableDouble(rs, "median_inr"),
                        getNullableDouble(rs, "mode_inr"),
                        getNullableDouble(rs, "min_inr"),
                        getNullableDouble(rs, "max_inr")
                ),
                Date.valueOf(departureDate)
        );
    }

    public List<FareSearchItem> searchFares(String origin, String destination, LocalDate departureDate) {
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (origin != null && !origin.isBlank()) {
            conditions.add("r.origin_code = ?");
            params.add(origin.trim().toUpperCase());
        }
        if (destination != null && !destination.isBlank()) {
            conditions.add("r.destination_code = ?");
            params.add(destination.trim().toUpperCase());
        }
        if (departureDate != null) {
            conditions.add("d.departure_date = ?");
            params.add(Date.valueOf(departureDate));
        }

        String whereClause = conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions);
        String sql = """
                SELECT r.route_code, r.origin_code, r.origin_airport,
                       r.destination_code, r.destination_airport,
                       d.departure_date, d.flight_count, d.mean_inr,
                       d.median_inr, d.mode_inr, d.min_inr, d.max_inr
                FROM daily_fare_stats d
                JOIN routes r ON r.route_id = d.route_id
                """ + whereClause + """
                ORDER BY d.departure_date, r.route_code
                """;

        return queryList(
                sql,
                (rs, rowNum) -> new FareSearchItem(
                        rs.getString("route_code"),
                        rs.getString("origin_code"),
                        rs.getString("origin_airport"),
                        rs.getString("destination_code"),
                        rs.getString("destination_airport"),
                        rs.getDate("departure_date").toLocalDate(),
                        rs.getInt("flight_count"),
                        getNullableDouble(rs, "mean_inr"),
                        getNullableDouble(rs, "median_inr"),
                        getNullableDouble(rs, "mode_inr"),
                        getNullableDouble(rs, "min_inr"),
                        getNullableDouble(rs, "max_inr")
                ),
                params.toArray()
        );
    }

    public List<RouteComparisonItem> findRouteComparison() {
        return queryList(
                """
                SELECT r.route_code, r.origin_code, r.destination_code,
                       ROUND(AVG(d.mean_inr), 2) AS average_fare,
                       COUNT(d.daily_id) AS date_records,
                       SUM(d.flight_count) AS total_flights
                FROM routes r
                LEFT JOIN daily_fare_stats d ON d.route_id = r.route_id
                GROUP BY r.route_id, r.route_code, r.origin_code, r.destination_code
                ORDER BY average_fare DESC
                """,
                (rs, rowNum) -> new RouteComparisonItem(
                        rs.getString("route_code"),
                        rs.getString("origin_code"),
                        rs.getString("destination_code"),
                        getNullableDouble(rs, "average_fare"),
                        rs.getLong("date_records"),
                        getNullableLong(rs, "total_flights")
                )
        );
    }

    public FreshnessRow findFreshnessSummary() {
        return queryOne(
                """
                SELECT COUNT(DISTINCT route_id) AS total_routes,
                       COUNT(*) AS total_daily_records,
                       COALESCE(SUM(flight_count), 0) AS total_flights_observed,
                       MIN(departure_date) AS earliest_date,
                       MAX(departure_date) AS latest_date
                FROM daily_fare_stats
                """,
                (rs, rowNum) -> {
                    Date earliest = rs.getDate("earliest_date");
                    Date latest = rs.getDate("latest_date");
                    return new FreshnessRow(
                            rs.getInt("total_routes"),
                            rs.getInt("total_daily_records"),
                            rs.getLong("total_flights_observed"),
                            earliest != null ? earliest.toLocalDate() : null,
                            latest != null ? latest.toLocalDate() : null
                    );
                }
        ).orElse(new FreshnessRow(0, 0, 0L, null, null));
    }

    public List<BasketObservationRow> findBasketObservations(Collection<String> routeCodes) {
        if (routeCodes == null || routeCodes.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(routeCodes.size(), "?"));
        String sql = """
                SELECT r.route_code, d.departure_date, d.flight_count,
                       d.mean_inr, d.median_inr, d.min_inr, d.max_inr
                FROM daily_fare_stats d
                JOIN routes r ON r.route_id = d.route_id
                WHERE r.route_code IN (""" + placeholders + """
                )
                ORDER BY d.departure_date, r.route_code
                """;
        return queryList(
                sql,
                (rs, rowNum) -> new BasketObservationRow(
                        rs.getString("route_code"),
                        rs.getDate("departure_date").toLocalDate(),
                        rs.getInt("flight_count"),
                        getNullableDouble(rs, "mean_inr"),
                        getNullableDouble(rs, "median_inr"),
                        getNullableDouble(rs, "min_inr"),
                        getNullableDouble(rs, "max_inr")
                ),
                routeCodes.toArray()
        );
    }

    public List<CheapestDateRow> findCheapestDateRows(long routeId) {
        return queryList(
                """
                SELECT d.departure_date, d.flight_count, d.min_inr, d.mean_inr, d.median_inr,
                       h.airline AS cheapest_airline, h.flight_number AS cheapest_flight_number
                FROM daily_fare_stats d
                LEFT JOIN flight_highlights h
                  ON h.route_id = d.route_id
                 AND h.departure_date = d.departure_date
                 AND h.highlight_type = 'cheapest'
                WHERE d.route_id = ?
                ORDER BY d.departure_date
                """,
                (rs, rowNum) -> new CheapestDateRow(
                        rs.getDate("departure_date").toLocalDate(),
                        rs.getInt("flight_count"),
                        getNullableDouble(rs, "min_inr"),
                        getNullableDouble(rs, "mean_inr"),
                        getNullableDouble(rs, "median_inr"),
                        rs.getString("cheapest_airline"),
                        rs.getString("cheapest_flight_number")
                ),
                routeId
        );
    }

    @Override
    protected DailyFareStatEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new DailyFareStatEntity(
                rs.getLong("daily_id"),
                rs.getLong("route_id"),
                rs.getDate("departure_date").toLocalDate(),
                rs.getInt("flight_count"),
                getNullableDouble(rs, "mean_inr"),
                getNullableDouble(rs, "median_inr"),
                getNullableDouble(rs, "mode_inr"),
                getNullableDouble(rs, "std_dev_inr"),
                getNullableDouble(rs, "variance_inr"),
                getNullableDouble(rs, "iqr_inr"),
                getNullableDouble(rs, "min_inr"),
                getNullableDouble(rs, "max_inr")
        );
    }

    public record FreshnessRow(
            int totalRoutes,
            int totalDailyRecords,
            long totalFlightsObserved,
            LocalDate earliestDate,
            LocalDate latestDate
    ) {
    }

    public record BasketObservationRow(
            String routeCode,
            LocalDate departureDate,
            int flightCount,
            Double meanInr,
            Double medianInr,
            Double minInr,
            Double maxInr
    ) {
    }

    public record CheapestDateRow(
            LocalDate departureDate,
            int flightCount,
            Double minInr,
            Double meanInr,
            Double medianInr,
            String cheapestAirline,
            String cheapestFlightNumber
    ) {
    }
}
