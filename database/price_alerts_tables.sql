-- Additive schema for BharatAir Price Drop Notifications (Phase 5A).
-- Preserves existing routes, daily_fare_stats, and flight_highlights tables and records.

USE bharatair_db;

CREATE TABLE IF NOT EXISTS price_alerts (
    alert_id INT AUTO_INCREMENT PRIMARY KEY,
    client_id VARCHAR(64) NOT NULL,
    customer_email VARCHAR(255) NOT NULL,
    route_code VARCHAR(16) NOT NULL,
    origin_code CHAR(3) NOT NULL,
    destination_code CHAR(3) NOT NULL,
    travel_date DATE NOT NULL,
    alert_type ENUM('target_fare', 'percent_drop') NOT NULL,
    target_fare_inr INT NULL,
    percent_drop DECIMAL(5, 2) NULL,
    baseline_fare_inr INT NULL,
    is_active TINYINT(1) NOT NULL DEFAULT 1,
    last_checked_at DATETIME NULL,
    last_observed_fare_inr INT NULL,
    last_triggered_fare_inr INT NULL,
    last_notified_at DATETIME NULL,
    notification_status VARCHAR(32) NOT NULL DEFAULT 'pending',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_alerts_active (is_active, route_code, travel_date),
    INDEX idx_alerts_client (client_id, customer_email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS alert_notifications (
    notification_id INT AUTO_INCREMENT PRIMARY KEY,
    alert_id INT NOT NULL,
    observed_fare_inr INT NOT NULL,
    trigger_reason VARCHAR(255) NOT NULL,
    status ENUM('sent', 'failed', 'skipped_duplicate') NOT NULL,
    error_message TEXT NULL,
    sent_at DATETIME NOT NULL,
    CONSTRAINT fk_notif_alert FOREIGN KEY (alert_id) REFERENCES price_alerts(alert_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
