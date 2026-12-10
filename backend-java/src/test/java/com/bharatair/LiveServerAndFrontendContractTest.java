package com.bharatair;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boots the real embedded Tomcat server and verifies HTTP/CORS communication
 * matching frontend/src/services/api.js and python-pipeline/analytics/api_connection.py.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LiveServerAndFrontendContractTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setupData() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(new ClassPathResource("test-schema.sql"));
        populator.execute(dataSource);

        jdbcTemplate.execute("DELETE FROM alert_notifications");
        jdbcTemplate.execute("DELETE FROM price_alerts");
        jdbcTemplate.execute("DELETE FROM flight_highlights");
        jdbcTemplate.execute("DELETE FROM daily_fare_stats");
        jdbcTemplate.execute("DELETE FROM routes");

        jdbcTemplate.update(
                "INSERT INTO routes (route_code, origin_code, origin_airport, destination_code, destination_airport) VALUES (?, ?, ?, ?, ?)",
                "DEL-BOM", "DEL", "Indira Gandhi International Airport", "BOM", "Chhatrapati Shivaji Maharaj International Airport"
        );
        Long routeId = jdbcTemplate.queryForObject("SELECT route_id FROM routes WHERE route_code = 'DEL-BOM'", Long.class);
        assertNotNull(routeId);

        jdbcTemplate.update(
                """
                INSERT INTO daily_fare_stats
                    (route_id, departure_date, flight_count, mean_inr, median_inr, mode_inr, std_dev_inr, variance_inr, iqr_inr, min_inr, max_inr)
                VALUES (?, '2026-12-03', 40, 5800.0, 5600.0, 5400.0, 700.0, 490000.0, 800.0, 4700.0, 8500.0)
                """,
                routeId
        );
        jdbcTemplate.update(
                """
                INSERT INTO flight_highlights
                    (route_id, departure_date, highlight_type, airline, flight_number, aircraft_model, from_airport, to_airport, fare_inr, co2_kg, departure_time, arrival_time, duration_min)
                VALUES (?, '2026-12-03', 'cheapest', 'IndiGo', '6E 2041', 'Airbus A320neo', 'Indira Gandhi International Airport', 'Chhatrapati Shivaji Maharaj International Airport', 4700.0, 118.0, '2026-12-03 07:00:00', '2026-12-03 09:15:00', 135)
                """,
                routeId
        );
    }

    @Test
    void frontendCorsAndAllApiClientFlowsWorkOverHttp() throws Exception {
        String baseUrl = "http://localhost:" + port;
        String viteOrigin = "http://localhost:5173";

        // 1. CORS preflight as sent by browser fetch from Vite (http://localhost:5173)
        HttpRequest preflight = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/alerts"))
                .header("Origin", viteOrigin)
                .header("Access-Control-Request-Method", "PATCH")
                .header("Access-Control-Request-Headers", "Content-Type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> preflightRes = http.send(preflight, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, preflightRes.statusCode());
        assertEquals(viteOrigin, preflightRes.headers().firstValue("Access-Control-Allow-Origin").orElse(null));

        // 2. GET /api/routes with Origin header (api.js getAvailableRoutes)
        HttpResponse<String> routesRes = http.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/routes"))
                        .header("Origin", viteOrigin)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, routesRes.statusCode());
        assertEquals(viteOrigin, routesRes.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        JsonNode routesJson = objectMapper.readTree(routesRes.body());
        assertEquals("DEL-BOM", routesJson.get(0).get("route_code").asText());

        // 3. GET /api/index (api.js getAirfareIndex)
        HttpResponse<String> indexRes = http.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/index")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, indexRes.statusCode());
        JsonNode indexJson = objectMapper.readTree(indexRes.body());
        assertEquals("2026-12-03", indexJson.get("base_date").asText());

        // 4. POST /api/advisor/ask (api.js askTravelAdvisor)
        HttpResponse<String> advisorRes = http.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/advisor/ask"))
                        .header("Content-Type", "application/json")
                        .header("Origin", viteOrigin)
                        .POST(HttpRequest.BodyPublishers.ofString("""
                                {"question":"Should I book DEL to BOM?","origin":"DEL","destination":"BOM"}
                                """))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, advisorRes.statusCode());
        JsonNode advisorJson = objectMapper.readTree(advisorRes.body());
        assertTrue(advisorJson.get("route_found").asBoolean());

        // 5. Python pipeline compatibility over live HTTP (/airfare-data & /analytics/results)
        HttpResponse<String> airfareRes = http.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/airfare-data")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, airfareRes.statusCode());
        JsonNode airfareJson = objectMapper.readTree(airfareRes.body());
        assertTrue(airfareJson.get("total_routes").asInt() > 0);
        assertTrue(airfareJson.get("data").isObject());

        HttpResponse<String> analyticsPost = http.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/analytics/results"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("""
                                {"base_date":"2026-12-03","bharatair_index":{"2026-12-03":100.0}}
                                """))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, analyticsPost.statusCode());
        assertEquals("success", objectMapper.readTree(analyticsPost.body()).get("status").asText());

        Files.deleteIfExists(Path.of(System.getProperty("java.io.tmpdir"), "bharatair_test_results.json"));
    }
}
