package com.bharatair.config;

import jakarta.annotation.PostConstruct;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Safely ensures alert tables exist using additive CREATE TABLE IF NOT EXISTS DDL.
 * Existing routes, daily_fare_stats, and flight_highlights tables and data are never altered.
 */
@Component
public class DatabaseInitializer {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    private static final List<String> ALERT_TABLE_STATEMENTS = List.of(
            """
            CREATE TABLE IF NOT EXISTS price_alerts (
                alert_id INT AUTO_INCREMENT PRIMARY KEY,
                client_id VARCHAR(64) NOT NULL,
                customer_email VARCHAR(255) NOT NULL,
                route_code VARCHAR(16) NOT NULL,
                origin_code CHAR(3) NOT NULL,
                destination_code CHAR(3) NOT NULL,
                travel_date DATE NOT NULL,
                alert_type VARCHAR(32) NOT NULL,
                target_fare_inr INT NULL,
                percent_drop DECIMAL(5, 2) NULL,
                baseline_fare_inr INT NULL,
                is_active TINYINT(1) NOT NULL DEFAULT 1,
                last_checked_at DATETIME NULL,
                last_observed_fare_inr INT NULL,
                last_triggered_fare_inr INT NULL,
                last_notified_at DATETIME NULL,
                notification_status VARCHAR(32) NOT NULL DEFAULT 'pending',
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS alert_notifications (
                notification_id INT AUTO_INCREMENT PRIMARY KEY,
                alert_id INT NOT NULL,
                observed_fare_inr INT NOT NULL,
                trigger_reason VARCHAR(255) NOT NULL,
                status VARCHAR(32) NOT NULL,
                error_message TEXT NULL,
                sent_at DATETIME NOT NULL,
                CONSTRAINT fk_notif_alert FOREIGN KEY (alert_id) REFERENCES price_alerts(alert_id) ON DELETE CASCADE
            )
            """
    );

    private final JdbcTemplate jdbcTemplate;
    private final AppProperties appProperties;
    private volatile boolean initialized = false;

    public DatabaseInitializer(JdbcTemplate jdbcTemplate, AppProperties appProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.appProperties = appProperties;
    }

    @PostConstruct
    public void onStartup() {
        if (!appProperties.getAlerts().isEnsureTablesOnStartup()) {
            return;
        }
        try {
            ensureAlertTables();
        } catch (Exception ex) {
            log.warn("Deferred alert table initialization (database may not be reachable yet): {}", ex.getMessage());
        }
    }

    public synchronized void ensureAlertTables() {
        if (initialized) {
            return;
        }
        for (String ddl : ALERT_TABLE_STATEMENTS) {
            jdbcTemplate.execute(ddl);
        }
        ensureIndexes();
        initialized = true;
    }

    private void ensureIndexes() {
        try {
            Integer activeIdxCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM information_schema.statistics
                    WHERE table_schema = DATABASE()
                      AND table_name = 'price_alerts'
                      AND index_name = 'idx_alerts_active'
                    """,
                    Integer.class
            );
            if (activeIdxCount != null && activeIdxCount == 0) {
                jdbcTemplate.execute("CREATE INDEX idx_alerts_active ON price_alerts (is_active, route_code, travel_date)");
            }
            Integer clientIdxCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM information_schema.statistics
                    WHERE table_schema = DATABASE()
                      AND table_name = 'price_alerts'
                      AND index_name = 'idx_alerts_client'
                    """,
                    Integer.class
            );
            if (clientIdxCount != null && clientIdxCount == 0) {
                jdbcTemplate.execute("CREATE INDEX idx_alerts_client ON price_alerts (client_id, customer_email)");
            }
        } catch (Exception ex) {
            log.debug("Skipping optional MySQL index check (e.g. non-MySQL test DB): {}", ex.getMessage());
        }
    }
}
