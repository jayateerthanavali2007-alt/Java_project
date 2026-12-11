package com.bharatair.repository;

import com.bharatair.entity.AlertNotificationEntity;
import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.exception.JdbcDatabaseException;
import java.sql.Connection;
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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Repository;

/**
 * Pure JDBC repository for managing price alerts and notification logs.
 */
@Repository
public class AlertRepository extends AbstractJdbcRepository<PriceAlertEntity, Long> {

    public AlertRepository(DataSource dataSource) {
        super(dataSource);
    }

    @Override
    public Optional<PriceAlertEntity> findById(Long alertId) {
        return alertId == null ? Optional.empty() : findById(alertId.longValue());
    }

    public Optional<PriceAlertEntity> findById(long alertId) {
        return queryOne("SELECT * FROM price_alerts WHERE alert_id = ?", alertId);
    }

    @Override
    public List<PriceAlertEntity> findAll() {
        return queryList("SELECT * FROM price_alerts ORDER BY created_at DESC, alert_id DESC");
    }

    @Override
    public long count() {
        return queryCount("price_alerts");
    }

    public Optional<Integer> lookupBaselineFare(long routeId, LocalDate travelDate) {
        List<Integer> rows = queryList(
                """
                SELECT min_inr, mean_inr, flight_count
                FROM daily_fare_stats
                WHERE route_id = ? AND departure_date = ?
                """,
                (rs, rowNum) -> {
                    int fc = rs.getInt("flight_count");
                    if (fc <= 0) {
                        return null;
                    }
                    Double minVal = getNullableDouble(rs, "min_inr");
                    Double meanVal = getNullableDouble(rs, "mean_inr");
                    Double raw = minVal != null ? minVal : meanVal;
                    if (raw == null || raw <= 0.0) {
                        return null;
                    }
                    return (int) Math.round(raw);
                },
                routeId,
                Date.valueOf(travelDate)
        );
        return rows.stream().filter(val -> val != null && val > 0).findFirst();
    }

    public PriceAlertEntity insertAlert(
            String clientId,
            String customerEmail,
            String routeCode,
            String originCode,
            String destinationCode,
            LocalDate travelDate,
            String alertType,
            Integer targetFareInr,
            Double percentDrop,
            Integer baselineFareInr
    ) {
        String sql = """
                INSERT INTO price_alerts
                    (client_id, customer_email, route_code, origin_code, destination_code,
                     travel_date, alert_type, target_fare_inr, percent_drop, baseline_fare_inr,
                     is_active, last_observed_fare_inr, notification_status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, 'pending')
                """;
        long generatedId;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, clientId);
            ps.setString(2, customerEmail);
            ps.setString(3, routeCode);
            ps.setString(4, originCode);
            ps.setString(5, destinationCode);
            ps.setDate(6, Date.valueOf(travelDate));
            ps.setString(7, alertType);
            if (targetFareInr != null) {
                ps.setInt(8, targetFareInr);
            } else {
                ps.setNull(8, Types.INTEGER);
            }
            if (percentDrop != null) {
                ps.setDouble(9, percentDrop);
            } else {
                ps.setNull(9, Types.DECIMAL);
            }
            if (baselineFareInr != null) {
                ps.setInt(10, baselineFareInr);
                ps.setInt(11, baselineFareInr);
            } else {
                ps.setNull(10, Types.INTEGER);
                ps.setNull(11, Types.INTEGER);
            }
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                generatedId = readAlertGeneratedId(keys);
            }
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC insert alert failed: " + ex.getMessage(), ex);
        }
        return findById(generatedId).orElseThrow();
    }

    public List<PriceAlertEntity> findByClient(String clientId, String customerEmail) {
        if (customerEmail != null && !customerEmail.isBlank()) {
            return queryList(
                    """
                    SELECT * FROM price_alerts
                    WHERE client_id = ? AND customer_email = ?
                    ORDER BY created_at DESC, alert_id DESC
                    """,
                    clientId.trim(),
                    customerEmail.trim().toLowerCase()
            );
        }
        return queryList(
                """
                SELECT * FROM price_alerts
                WHERE client_id = ?
                ORDER BY created_at DESC, alert_id DESC
                """,
                clientId.trim()
        );
    }

    public Map<Long, List<AlertNotificationEntity>> findNotificationsByAlertIds(List<Long> alertIds) {
        if (alertIds == null || alertIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(alertIds.size(), "?"));
        String sql = """
                SELECT notification_id, alert_id, observed_fare_inr, trigger_reason,
                       status, error_message, sent_at
                FROM alert_notifications
                WHERE alert_id IN (""" + placeholders + """
                )
                ORDER BY sent_at DESC, notification_id DESC
                """;
        List<AlertNotificationEntity> rows = queryList(
                sql,
                (rs, rowNum) -> new AlertNotificationEntity(
                        rs.getLong("notification_id"),
                        rs.getLong("alert_id"),
                        rs.getInt("observed_fare_inr"),
                        rs.getString("trigger_reason"),
                        rs.getString("status"),
                        rs.getString("error_message"),
                        toLocalDateTime(rs.getTimestamp("sent_at"))
                ),
                alertIds.toArray()
        );

        Map<Long, List<AlertNotificationEntity>> grouped = new LinkedHashMap<>();
        for (AlertNotificationEntity item : rows) {
            grouped.computeIfAbsent(item.alertId(), k -> new ArrayList<>()).add(item);
        }
        return grouped;
    }

    public Optional<PriceAlertEntity> updateStatus(long alertId, String clientId, boolean isActive) {
        int activeBit = isActive ? 1 : 0;
        executeUpdate(
                """
                UPDATE price_alerts
                SET is_active = ?,
                    notification_status = CASE
                        WHEN ? = 0 THEN 'inactive'
                        WHEN notification_status = 'inactive' THEN 'pending'
                        ELSE notification_status
                    END
                WHERE alert_id = ? AND client_id = ?
                """,
                activeBit,
                activeBit,
                alertId,
                clientId.trim()
        );
        return queryOne(
                "SELECT * FROM price_alerts WHERE alert_id = ? AND client_id = ?",
                alertId,
                clientId.trim()
        );
    }

    public boolean deleteAlert(long alertId, String clientId) {
        int affected = executeUpdate(
                "DELETE FROM price_alerts WHERE alert_id = ? AND client_id = ?",
                alertId,
                clientId.trim()
        );
        return affected > 0;
    }

    public List<ActiveAlertFareRow> findActiveAlertsWithCurrentFares() {
        return queryList(
                """
                SELECT a.*, d.min_inr, d.mean_inr, d.flight_count
                FROM price_alerts a
                LEFT JOIN routes r ON r.route_code = a.route_code
                LEFT JOIN daily_fare_stats d
                  ON d.route_id = r.route_id AND d.departure_date = a.travel_date
                WHERE a.is_active = 1
                ORDER BY a.alert_id ASC
                """,
                (rs, rowNum) -> new ActiveAlertFareRow(
                        mapRow(rs, rowNum),
                        getNullableDouble(rs, "min_inr"),
                        getNullableDouble(rs, "mean_inr"),
                        getNullableInt(rs, "flight_count")
                )
        );
    }

    public void markCheckedNoData(long alertId, LocalDateTime checkedAt) {
        executeUpdate(
                "UPDATE price_alerts SET last_checked_at = ? WHERE alert_id = ?",
                Timestamp.valueOf(checkedAt),
                alertId
        );
    }

    public void markMonitoring(long alertId, LocalDateTime checkedAt, int observedFare, int baseline) {
        executeUpdate(
                """
                UPDATE price_alerts
                SET last_checked_at = ?,
                    last_observed_fare_inr = ?,
                    baseline_fare_inr = COALESCE(baseline_fare_inr, ?),
                    notification_status = CASE
                        WHEN notification_status = 'pending' THEN 'monitoring'
                        ELSE notification_status
                    END
                WHERE alert_id = ?
                """,
                Timestamp.valueOf(checkedAt),
                observedFare,
                baseline,
                alertId
        );
    }

    public void markDuplicateChecked(long alertId, LocalDateTime checkedAt, int observedFare) {
        executeUpdate(
                "UPDATE price_alerts SET last_checked_at = ?, last_observed_fare_inr = ? WHERE alert_id = ?",
                Timestamp.valueOf(checkedAt),
                observedFare,
                alertId
        );
    }

    public void markNotified(
            long alertId,
            LocalDateTime checkedAt,
            int observedFare,
            int baseline,
            String notifStatus
    ) {
        executeUpdate(
                """
                UPDATE price_alerts
                SET last_checked_at = ?,
                    last_observed_fare_inr = ?,
                    baseline_fare_inr = COALESCE(baseline_fare_inr, ?),
                    last_triggered_fare_inr = CASE WHEN ? = 'sent' THEN ? ELSE last_triggered_fare_inr END,
                    last_notified_at = ?,
                    notification_status = ?
                WHERE alert_id = ?
                """,
                Timestamp.valueOf(checkedAt),
                observedFare,
                baseline,
                notifStatus,
                observedFare,
                Timestamp.valueOf(checkedAt),
                notifStatus,
                alertId
        );
    }

    public void insertNotification(
            long alertId,
            int observedFare,
            String triggerReason,
            String status,
            String errorMessage,
            LocalDateTime sentAt
    ) {
        String sql = """
                INSERT INTO alert_notifications
                    (alert_id, observed_fare_inr, trigger_reason, status, error_message, sent_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, alertId);
            ps.setInt(2, observedFare);
            ps.setString(3, triggerReason);
            ps.setString(4, status);
            if (errorMessage != null) {
                ps.setString(5, errorMessage);
            } else {
                ps.setNull(5, Types.VARCHAR);
            }
            ps.setTimestamp(6, Timestamp.valueOf(sentAt));
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new JdbcDatabaseException("JDBC insert notification failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    protected PriceAlertEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new PriceAlertEntity(
                rs.getLong("alert_id"),
                rs.getString("client_id"),
                rs.getString("customer_email"),
                rs.getString("route_code"),
                rs.getString("origin_code"),
                rs.getString("destination_code"),
                rs.getDate("travel_date").toLocalDate(),
                rs.getString("alert_type"),
                getNullableInt(rs, "target_fare_inr"),
                getNullableDouble(rs, "percent_drop"),
                getNullableInt(rs, "baseline_fare_inr"),
                rs.getInt("is_active") != 0,
                toLocalDateTime(rs.getTimestamp("last_checked_at")),
                getNullableInt(rs, "last_observed_fare_inr"),
                getNullableInt(rs, "last_triggered_fare_inr"),
                toLocalDateTime(rs.getTimestamp("last_notified_at")),
                rs.getString("notification_status"),
                toLocalDateTime(rs.getTimestamp("created_at"))
        );
    }

    private static long readAlertGeneratedId(ResultSet keys) throws SQLException {
        if (keys == null || !keys.next()) {
            throw new IllegalStateException("Failed to retrieve generated alert_id");
        }
        int colCount = keys.getMetaData().getColumnCount();
        for (int i = 1; i <= colCount; i++) {
            if ("alert_id".equalsIgnoreCase(keys.getMetaData().getColumnLabel(i))) {
                return keys.getLong(i);
            }
        }
        return keys.getLong(1);
    }

    public record ActiveAlertFareRow(
            PriceAlertEntity alert,
            Double minInr,
            Double meanInr,
            Integer flightCount
    ) {
    }
}
