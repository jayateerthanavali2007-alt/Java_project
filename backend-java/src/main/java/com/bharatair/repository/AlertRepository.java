package com.bharatair.repository;

import com.bharatair.entity.AlertNotificationEntity;
import com.bharatair.entity.PriceAlertEntity;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Repository for managing price alerts and notification logs in MySQL.
 */
@Repository
public class AlertRepository {

    private final JdbcTemplate jdbcTemplate;

    public AlertRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<Integer> lookupBaselineFare(long routeId, LocalDate travelDate) {
        List<Integer> rows = jdbcTemplate.query(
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
                    Object minObj = rs.getObject("min_inr");
                    Object meanObj = rs.getObject("mean_inr");
                    Double raw = minObj != null ? ((Number) minObj).doubleValue()
                            : (meanObj != null ? ((Number) meanObj).doubleValue() : null);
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
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    """
                    INSERT INTO price_alerts
                        (client_id, customer_email, route_code, origin_code, destination_code,
                         travel_date, alert_type, target_fare_inr, percent_drop, baseline_fare_inr,
                         is_active, last_observed_fare_inr, notification_status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, 'pending')
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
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
                ps.setNull(8, java.sql.Types.INTEGER);
            }
            if (percentDrop != null) {
                ps.setDouble(9, percentDrop);
            } else {
                ps.setNull(9, java.sql.Types.DECIMAL);
            }
            if (baselineFareInr != null) {
                ps.setInt(10, baselineFareInr);
                ps.setInt(11, baselineFareInr);
            } else {
                ps.setNull(10, java.sql.Types.INTEGER);
                ps.setNull(11, java.sql.Types.INTEGER);
            }
            return ps;
        }, keyHolder);

        Number key = extractGeneratedKey(keyHolder, "alert_id");
        if (key == null) {
            throw new IllegalStateException("Failed to retrieve generated alert_id");
        }
        return findById(key.longValue()).orElseThrow();
    }

    private static Number extractGeneratedKey(KeyHolder keyHolder, String columnName) {
        Map<String, Object> keys = keyHolder.getKeys();
        if (keys != null && !keys.isEmpty()) {
            for (Map.Entry<String, Object> entry : keys.entrySet()) {
                if (columnName.equalsIgnoreCase(entry.getKey()) && entry.getValue() instanceof Number n) {
                    return n;
                }
            }
            if (keys.size() == 1) {
                Object only = keys.values().iterator().next();
                if (only instanceof Number n) {
                    return n;
                }
            }
        }
        return keyHolder.getKey();
    }

    public Optional<PriceAlertEntity> findById(long alertId) {
        List<PriceAlertEntity> rows = jdbcTemplate.query(
                "SELECT * FROM price_alerts WHERE alert_id = ?",
                this::mapAlert,
                alertId
        );
        return rows.stream().findFirst();
    }

    public List<PriceAlertEntity> findByClient(String clientId, String customerEmail) {
        if (customerEmail != null && !customerEmail.isBlank()) {
            return jdbcTemplate.query(
                    """
                    SELECT * FROM price_alerts
                    WHERE client_id = ? AND customer_email = ?
                    ORDER BY created_at DESC, alert_id DESC
                    """,
                    this::mapAlert,
                    clientId.trim(),
                    customerEmail.trim().toLowerCase()
            );
        }
        return jdbcTemplate.query(
                """
                SELECT * FROM price_alerts
                WHERE client_id = ?
                ORDER BY created_at DESC, alert_id DESC
                """,
                this::mapAlert,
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
        List<AlertNotificationEntity> rows = jdbcTemplate.query(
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
            grouped.computeIfAbsent(item.alertId(), k -> new java.util.ArrayList<>()).add(item);
        }
        return grouped;
    }

    public Optional<PriceAlertEntity> updateStatus(long alertId, String clientId, boolean isActive) {
        int activeBit = isActive ? 1 : 0;
        jdbcTemplate.update(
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
        List<PriceAlertEntity> rows = jdbcTemplate.query(
                "SELECT * FROM price_alerts WHERE alert_id = ? AND client_id = ?",
                this::mapAlert,
                alertId,
                clientId.trim()
        );
        return rows.stream().findFirst();
    }

    public boolean deleteAlert(long alertId, String clientId) {
        int affected = jdbcTemplate.update(
                "DELETE FROM price_alerts WHERE alert_id = ? AND client_id = ?",
                alertId,
                clientId.trim()
        );
        return affected > 0;
    }

    public List<ActiveAlertFareRow> findActiveAlertsWithCurrentFares() {
        return jdbcTemplate.query(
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
                        mapAlert(rs, rowNum),
                        getNullableDouble(rs, "min_inr"),
                        getNullableDouble(rs, "mean_inr"),
                        getNullableInt(rs, "flight_count")
                )
        );
    }

    public void markCheckedNoData(long alertId, LocalDateTime checkedAt) {
        jdbcTemplate.update(
                "UPDATE price_alerts SET last_checked_at = ? WHERE alert_id = ?",
                Timestamp.valueOf(checkedAt),
                alertId
        );
    }

    public void markMonitoring(long alertId, LocalDateTime checkedAt, int observedFare, int baseline) {
        jdbcTemplate.update(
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
        jdbcTemplate.update(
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
        jdbcTemplate.update(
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
        jdbcTemplate.update(
                """
                INSERT INTO alert_notifications
                    (alert_id, observed_fare_inr, trigger_reason, status, error_message, sent_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                alertId,
                observedFare,
                triggerReason,
                status,
                errorMessage,
                Timestamp.valueOf(sentAt)
        );
    }

    private PriceAlertEntity mapAlert(ResultSet rs, int rowNum) throws SQLException {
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

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts != null ? ts.toLocalDateTime() : null;
    }

    private static Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val == null ? null : ((Number) val).intValue();
    }

    private static Double getNullableDouble(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val == null ? null : ((Number) val).doubleValue();
    }

    public record ActiveAlertFareRow(
            PriceAlertEntity alert,
            Double minInr,
            Double meanInr,
            Integer flightCount
    ) {
    }
}
