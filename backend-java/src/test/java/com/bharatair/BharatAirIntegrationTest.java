package com.bharatair;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BharatAirIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setupDatabase() {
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
        jdbcTemplate.update(
                "INSERT INTO routes (route_code, origin_code, origin_airport, destination_code, destination_airport) VALUES (?, ?, ?, ?, ?)",
                "BLR-DEL", "BLR", "Kempegowda International Airport", "DEL", "Indira Gandhi International Airport"
        );

        Long delBomId = jdbcTemplate.queryForObject("SELECT route_id FROM routes WHERE route_code = 'DEL-BOM'", Long.class);
        Long blrDelId = jdbcTemplate.queryForObject("SELECT route_id FROM routes WHERE route_code = 'BLR-DEL'", Long.class);
        assertNotNull(delBomId);
        assertNotNull(blrDelId);

        String[] dates = {"2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06", "2026-12-07"};
        int[] minFares = {4800, 5100, 4400, 5600, 4900};
        for (int i = 0; i < dates.length; i++) {
            jdbcTemplate.update(
                    """
                    INSERT INTO daily_fare_stats
                        (route_id, departure_date, flight_count, mean_inr, median_inr, mode_inr, std_dev_inr, variance_inr, iqr_inr, min_inr, max_inr)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    delBomId, dates[i], 30 + i, minFares[i] + 1200.0, minFares[i] + 900.0, minFares[i] + 500.0,
                    850.0, 722500.0, 900.0, (double) minFares[i], minFares[i] + 3500.0
            );
            jdbcTemplate.update(
                    """
                    INSERT INTO daily_fare_stats
                        (route_id, departure_date, flight_count, mean_inr, median_inr, mode_inr, std_dev_inr, variance_inr, iqr_inr, min_inr, max_inr)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    blrDelId, dates[i], 25 + i, minFares[i] + 1500.0, minFares[i] + 1100.0, minFares[i] + 700.0,
                    920.0, 846400.0, 1000.0, minFares[i] + 300.0, minFares[i] + 4200.0
            );
            jdbcTemplate.update(
                    """
                    INSERT INTO flight_highlights
                        (route_id, departure_date, highlight_type, airline, flight_number, aircraft_model, from_airport, to_airport, fare_inr, co2_kg, departure_time, arrival_time, duration_min)
                    VALUES (?, ?, 'cheapest', 'IndiGo', ?, 'Airbus A320neo', 'Kempegowda International Airport', 'Indira Gandhi International Airport', ?, 118, ?, ?, 165)
                    """,
                    blrDelId, dates[i], "6E " + (200 + i), minFares[i] + 300.0,
                    dates[i] + " 06:30:00", dates[i] + " 09:15:00"
            );
            jdbcTemplate.update(
                    """
                    INSERT INTO flight_highlights
                        (route_id, departure_date, highlight_type, airline, flight_number, aircraft_model, from_airport, to_airport, fare_inr, co2_kg, departure_time, arrival_time, duration_min)
                    VALUES (?, ?, 'highest', 'Air India', ?, 'Boeing 787-8', 'Kempegowda International Airport', 'Indira Gandhi International Airport', ?, 162, ?, ?, 170)
                    """,
                    blrDelId, dates[i], "AI " + (800 + i), minFares[i] + 4200.0,
                    dates[i] + " 18:30:00", dates[i] + " 21:20:00"
            );
        }
    }

    @Test
    void healthAndSwaggerEndpointsWork() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("BharatAir Index Backend is running!")));

        mockMvc.perform(get("/docs"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui.html"));
    }

    @Test
    void routeFareIndexRecommendationAndAdvisorEndpointsWork() throws Exception {
        mockMvc.perform(get("/api/routes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].route_code", is("BLR-DEL")));

        mockMvc.perform(get("/api/routes/BLR-DEL/fares"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route.route_code", is("BLR-DEL")))
                .andExpect(jsonPath("$.dates", hasSize(5)))
                .andExpect(jsonPath("$.dates[0].cheapest_flight.airline", is("IndiGo")));

        mockMvc.perform(get("/api/routes/ZZZ-XXX/fares"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("Route not found")));

        mockMvc.perform(get("/api/fares/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/fares/search").param("origin", "BLR").param("destination", "DEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));

        mockMvc.perform(get("/api/analytics/route-comparison"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/index"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base_date", is("2026-12-03")))
                .andExpect(jsonPath("$.latest.active_routes", is(1)));

        mockMvc.perform(get("/api/index/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history", hasSize(5)));

        mockMvc.perform(get("/api/routes/BLR-DEL/recommendations")
                        .param("travel_date", "2026-12-05")
                        .param("current_fare", "4700"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route.route_code", is("BLR-DEL")))
                .andExpect(jsonPath("$.fare_context.is_live_airline_quote", is(true)));

        mockMvc.perform(get("/api/routes/BLR-DEL/cheapest-dates")
                        .param("start_date", "2026-12-03")
                        .param("end_date", "2026-12-07")
                        .param("selected_date", "2026-12-06"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cheapest_date.date", is("2026-12-05")));

        mockMvc.perform(get("/api/routes/BLR-DEL/alternatives")
                        .param("travel_date", "2026-12-06"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alternatives", hasSize(greaterThan(0))));

        mockMvc.perform(post("/api/advisor/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Should I book BLR to DEL now?",
                                  "origin": "BLR",
                                  "destination": "DEL",
                                  "travel_date": "2026-12-05",
                                  "start_date": "2026-12-03",
                                  "end_date": "2026-12-07",
                                  "budget_inr": 6000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route_found", is(true)))
                .andExpect(jsonPath("$.resolved_route", is("BLR-DEL")))
                .andExpect(jsonPath("$.explanation_mode", is("deterministic_java_fallback")));
    }

    @Test
    void alertCrudAndEvaluationLifecycleMatchesFrontendContract() throws Exception {
        String clientId = "test-client-123456";

        MvcResult createResult = mockMvc.perform(post("/api/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "client_id": "%s",
                                  "customer_email": "traveler@example.com",
                                  "origin_code": "BLR",
                                  "destination_code": "DEL",
                                  "travel_date": "2026-12-05",
                                  "alert_type": "target_fare",
                                  "target_fare_inr": 5000
                                }
                                """.formatted(clientId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.route_code", is("BLR-DEL")))
                .andExpect(jsonPath("$.is_active", is(true)))
                .andReturn();

        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long alertId = created.get("alert_id").asLong();

        mockMvc.perform(get("/api/alerts").param("client_id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].alert_id", is((int) alertId)));

        mockMvc.perform(post("/api/alerts/check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts_checked", is(1)))
                .andExpect(jsonPath("$.triggered", is(1)));

        // Validation and ownership error checks (FastAPI-compatible {"detail": ...})
        mockMvc.perform(post("/api/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "client_id": "short",
                                  "customer_email": "bad-email",
                                  "origin_code": "BLR",
                                  "destination_code": "DEL",
                                  "travel_date": "2026-12-05",
                                  "alert_type": "target_fare",
                                  "target_fare_inr": 5000
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").isNotEmpty());

        mockMvc.perform(patch("/api/alerts/{id}", alertId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "client_id": "other-client-99999",
                                  "is_active": false
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").isNotEmpty());

        mockMvc.perform(patch("/api/alerts/{id}", alertId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "client_id": "%s",
                                  "is_active": false
                                }
                                """.formatted(clientId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_active", is(false)))
                .andExpect(jsonPath("$.notification_status", is("inactive")));

        mockMvc.perform(delete("/api/alerts/{id}", alertId).param("client_id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("deleted")))
                .andExpect(jsonPath("$.alert_id", is((int) alertId)));

        mockMvc.perform(get("/api/alerts").param("client_id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void pipelineCompatAndDryRunDatasetImportEndpointsWork() throws Exception {
        mockMvc.perform(get("/airfare-data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_routes", greaterThan(0)))
                .andExpect(jsonPath("$.data").isMap());

        MvcResult postResults = mockMvc.perform(post("/analytics/results")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "base_date": "2026-12-03",
                                  "bharatair_index": {"2026-12-03": 100.0}
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")))
                .andReturn();
        assertTrue(postResults.getResponse().getContentAsString().contains("stored successfully"));

        mockMvc.perform(get("/analytics/results"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base_date", is("2026-12-03")));

        Files.deleteIfExists(Path.of(System.getProperty("java.io.tmpdir"), "bharatair_test_results.json"));

        mockMvc.perform(get("/api/import/files"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", greaterThan(0)));

        MvcResult dryRunRes = mockMvc.perform(post("/api/import")
                        .param("file", "india_airfare_index_2026-12-03.json")
                        .param("limit", "3")
                        .param("dry_run", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("dry_run_completed")))
                .andExpect(jsonPath("$.results[0].routes_processed", is(3)))
                .andReturn();

        JsonNode dryJson = objectMapper.readTree(dryRunRes.getResponse().getContentAsString());
        assertEquals(3, dryJson.get("results").get(0).get("routes_processed").asInt());

        // Path traversal & missing dataset protection
        mockMvc.perform(post("/api/import")
                        .param("file", "../secret.json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").isNotEmpty());

        mockMvc.perform(post("/api/import")
                        .param("file", "does_not_exist.json"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").isNotEmpty());

        // Real batch upsert import (limit=2) into H2 in MySQL mode
        mockMvc.perform(post("/api/import")
                        .param("file", "india_airfare_index_2026-12-03.json")
                        .param("limit", "2")
                        .param("dry_run", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("completed")))
                .andExpect(jsonPath("$.results[0].routes_processed", is(2)));
    }
}
