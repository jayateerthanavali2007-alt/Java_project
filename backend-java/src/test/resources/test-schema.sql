CREATE TABLE IF NOT EXISTS routes (
    route_id BIGINT NOT NULL AUTO_INCREMENT,
    route_code VARCHAR(15) NOT NULL,
    origin_code CHAR(3) NOT NULL,
    origin_airport VARCHAR(150) NOT NULL,
    destination_code CHAR(3) NOT NULL,
    destination_airport VARCHAR(150) NOT NULL,
    PRIMARY KEY (route_id),
    UNIQUE (route_code)
);

CREATE TABLE IF NOT EXISTS daily_fare_stats (
    daily_id BIGINT NOT NULL AUTO_INCREMENT,
    route_id BIGINT NOT NULL,
    departure_date DATE NOT NULL,
    flight_count INT NOT NULL,
    mean_inr DECIMAL(14,2) NULL,
    median_inr DECIMAL(14,2) NULL,
    mode_inr DECIMAL(14,2) NULL,
    std_dev_inr DECIMAL(14,2) NULL,
    variance_inr DECIMAL(20,2) NULL,
    iqr_inr DECIMAL(14,2) NULL,
    min_inr DECIMAL(14,2) NULL,
    max_inr DECIMAL(14,2) NULL,
    PRIMARY KEY (daily_id),
    UNIQUE (route_id, departure_date),
    CONSTRAINT fk_daily_stats_route FOREIGN KEY (route_id) REFERENCES routes(route_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS flight_highlights (
    highlight_id BIGINT NOT NULL AUTO_INCREMENT,
    route_id BIGINT NOT NULL,
    departure_date DATE NOT NULL,
    highlight_type VARCHAR(16) NOT NULL,
    airline VARCHAR(100) NOT NULL,
    flight_number VARCHAR(20) NOT NULL,
    aircraft_model VARCHAR(120) NOT NULL,
    from_airport VARCHAR(150) NOT NULL,
    to_airport VARCHAR(150) NOT NULL,
    fare_inr DECIMAL(14,2) NOT NULL,
    co2_kg DECIMAL(10,2) NULL,
    departure_time DATETIME NULL,
    arrival_time DATETIME NULL,
    duration_min INT NOT NULL,
    PRIMARY KEY (highlight_id),
    UNIQUE (route_id, departure_date, highlight_type),
    CONSTRAINT fk_highlights_route FOREIGN KEY (route_id) REFERENCES routes(route_id) ON DELETE CASCADE
);
