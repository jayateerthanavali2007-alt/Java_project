CREATE DATABASE IF NOT EXISTS bharatair_db;
USE bharatair_db;

CREATE TABLE IF NOT EXISTS routes (
    route_id INT UNSIGNED NOT NULL AUTO_INCREMENT,
    route_code VARCHAR(15) NOT NULL,
    origin_code CHAR(3) NOT NULL,
    origin_airport VARCHAR(150) NOT NULL,
    destination_code CHAR(3) NOT NULL,
    destination_airport VARCHAR(150) NOT NULL,
    PRIMARY KEY (route_id),
    UNIQUE KEY uq_routes_route_code (route_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS daily_fare_stats (
    daily_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    route_id INT UNSIGNED NOT NULL,
    departure_date DATE NOT NULL,
    flight_count INT UNSIGNED NOT NULL,
    mean_inr DECIMAL(14,2) NULL,
    median_inr DECIMAL(14,2) NULL,
    mode_inr DECIMAL(14,2) NULL,
    std_dev_inr DECIMAL(14,2) NULL,
    variance_inr DECIMAL(20,2) NULL,
    iqr_inr DECIMAL(14,2) NULL,
    min_inr DECIMAL(14,2) NULL,
    max_inr DECIMAL(14,2) NULL,
    PRIMARY KEY (daily_id),
    UNIQUE KEY uq_daily_route_date (route_id, departure_date),
    CONSTRAINT fk_daily_stats_route
        FOREIGN KEY (route_id) REFERENCES routes(route_id)
        ON DELETE CASCADE,
    INDEX idx_daily_departure_date (departure_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS flight_highlights (
    highlight_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    route_id INT UNSIGNED NOT NULL,
    departure_date DATE NOT NULL,
    highlight_type ENUM('cheapest', 'highest') NOT NULL,
    airline VARCHAR(100) NOT NULL,
    flight_number VARCHAR(20) NOT NULL,
    aircraft_model VARCHAR(120) NOT NULL,
    from_airport VARCHAR(150) NOT NULL,
    to_airport VARCHAR(150) NOT NULL,
    fare_inr DECIMAL(14,2) NOT NULL,
    co2_kg DECIMAL(10,2) NULL,
    departure_time DATETIME NULL,
    arrival_time DATETIME NULL,
    duration_min SMALLINT UNSIGNED NOT NULL,
    PRIMARY KEY (highlight_id),
    UNIQUE KEY uq_highlight_route_date_type (route_id, departure_date, highlight_type),
    CONSTRAINT fk_highlights_route
        FOREIGN KEY (route_id) REFERENCES routes(route_id)
        ON DELETE CASCADE,
    INDEX idx_highlight_date (departure_date),
    INDEX idx_highlight_airline (airline)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
