package com.bharatair.config;

import com.bharatair.dto.ImportSummaryResponse;
import com.bharatair.service.DatasetImportService;
import com.bharatair.service.DatasetImportService.DatasetSource;
import jakarta.annotation.PostConstruct;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Pure JDBC database initializer using {@link Connection}, {@link Statement}, and {@link DatabaseMetaData}.
 *
 * <ul>
 *   <li>On embedded H2: safely creates all 5 core/alert tables and seeds `routes`, `daily_fare_stats`,
 *       and `flight_highlights` from `datasets/india_airfare_index_*.json` ONLY when `routes` is empty
 *       and `bharatair.database.seed-if-empty=true`.</li>
 *   <li>On MySQL: safely ensures `price_alerts` and `alert_notifications` tables exist without altering
 *       existing tables or data.</li>
 * </ul>
 */
@Component
public class DatabaseInitializer {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    private static final List<String> CORE_H2_TABLE_STATEMENTS = List.of(
            """
            CREATE TABLE IF NOT EXISTS routes (
                route_id BIGINT NOT NULL AUTO_INCREMENT,
                route_code VARCHAR(15) NOT NULL,
                origin_code CHAR(3) NOT NULL,
                origin_airport VARCHAR(150) NOT NULL,
                destination_code CHAR(3) NOT NULL,
                destination_airport VARCHAR(150) NOT NULL,
                PRIMARY KEY (route_id),
                UNIQUE (route_code)
            )
            """,
            """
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
            )
            """,
            """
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
            )
            """
    );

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

    private final DataSource dataSource;
    private final AppProperties appProperties;
    private final DatasetImportService datasetImportService;
    private volatile boolean initialized = false;

    public DatabaseInitializer(
            DataSource dataSource,
            AppProperties appProperties,
            DatasetImportService datasetImportService
    ) {
        this.dataSource = dataSource;
        this.appProperties = appProperties;
        this.datasetImportService = datasetImportService;
    }

    @PostConstruct
    public void onStartup() {
        if (!appProperties.getAlerts().isEnsureTablesOnStartup()) {
            return;
        }
        try {
            ensureAlertTables();
        } catch (Exception ex) {
            log.warn("Deferred database initialization (database may not be reachable yet): {}", ex.getMessage());
        }
    }

    public synchronized void ensureAlertTables() {
        if (initialized) {
            return;
        }
        boolean isH2 = false;
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String product = meta.getDatabaseProductName();
            isH2 = product != null && product.toLowerCase().contains("h2");
            log.info("JDBC connected to {} ({})", product, meta.getDriverName());

            try (Statement stmt = conn.createStatement()) {
                if (isH2) {
                    for (String ddl : CORE_H2_TABLE_STATEMENTS) {
                        stmt.execute(ddl);
                    }
                }
                for (String ddl : ALERT_TABLE_STATEMENTS) {
                    stmt.execute(ddl);
                }
            }
            if (!isH2) {
                ensureMysqlIndexes(conn);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed during JDBC schema initialization: " + ex.getMessage(), ex);
        }

        if (isH2 && appProperties.getDatabase().isSeedIfEmpty()) {
            seedEmbeddedDatabaseIfEmpty();
        }
        initialized = true;
    }

    private void seedEmbeddedDatabaseIfEmpty() {
        long existingRoutes = countRoutes();
        if (existingRoutes > 0) {
            log.info("Embedded H2 database already contains {} routes; skipping initial seed.", existingRoutes);
            return;
        }
        try {
            List<DatasetSource> sources = datasetImportService.discoverDatasetSources();
            if (sources.isEmpty()) {
                log.warn("No india_airfare_index_*.json dataset files found to seed embedded H2 database.");
                return;
            }
            for (DatasetSource source : sources) {
                ImportSummaryResponse summary = datasetImportService.importDataset(source, 500, null, false);
                log.info("Seeded embedded H2 from {}: routes={}, daily={}, highlights={}",
                        summary.file(), summary.routesProcessed(), summary.dailyProcessed(), summary.highlightsProcessed());
            }
        } catch (Exception ex) {
            log.warn("Failed seeding embedded H2 database: {}", ex.getMessage());
        }
    }

    private long countRoutes() {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM routes");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException ex) {
            return 0L;
        }
    }

    private void ensureMysqlIndexes(Connection conn) {
        try {
            if (indexCount(conn, "idx_alerts_active") == 0) {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute("CREATE INDEX idx_alerts_active ON price_alerts (is_active, route_code, travel_date)");
                }
            }
            if (indexCount(conn, "idx_alerts_client") == 0) {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute("CREATE INDEX idx_alerts_client ON price_alerts (client_id, customer_email)");
                }
            }
        } catch (SQLException ex) {
            log.debug("Skipping optional MySQL index check: {}", ex.getMessage());
        }
    }

    private int indexCount(Connection conn, String indexName) throws SQLException {
        String sql = """
                SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE()
                  AND table_name = 'price_alerts'
                  AND index_name = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, indexName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
