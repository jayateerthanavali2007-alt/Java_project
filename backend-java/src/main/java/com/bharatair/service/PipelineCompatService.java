package com.bharatair.service;

import com.bharatair.config.AppProperties;
import com.bharatair.exception.ResourceNotFoundException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * Compatibility service replacing bharatair-index/backend_2/main.py so the retained
 * Python analytics CSV pipeline (python-pipeline/analytics) continues operating seamlessly.
 */
@Service
public class PipelineCompatService {

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final AtomicReference<Map<String, Object>> latestAnalyticsResults = new AtomicReference<>();

    public PipelineCompatService(AppProperties appProperties, ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> getAirfareData() throws IOException {
        Path datasetsDir = resolveDatasetsDir();
        Path target = datasetsDir.resolve("india_airfare_index_2026-12-03.json");
        Map<String, Object> data;
        if (Files.exists(target)) {
            data = objectMapper.readValue(
                    target.toFile(),
                    new TypeReference<Map<String, Object>>() {
                    }
            );
        } else {
            ClassPathResource resource = new ClassPathResource("datasets/india_airfare_index_2026-12-03.json");
            if (!resource.exists()) {
                throw new ResourceNotFoundException("Airfare JSON file not found");
            }
            try (InputStream stream = resource.getInputStream()) {
                data = objectMapper.readValue(
                        stream,
                        new TypeReference<Map<String, Object>>() {
                        }
                );
            }
        }
        return Map.of(
                "total_routes", data.size(),
                "data", data
        );
    }

    public Map<String, String> saveAnalyticsResults(Map<String, Object> payload) throws IOException {
        latestAnalyticsResults.set(payload);
        Path path = resolveResultsFile();
        if (path != null) {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), payload);
        }
        return Map.of(
                "status", "success",
                "message", "BharatAir analytics results stored successfully."
        );
    }

    public Map<String, Object> getAnalyticsResults() throws IOException {
        Map<String, Object> cached = latestAnalyticsResults.get();
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }
        Path path = resolveResultsFile();
        if (path != null && Files.exists(path)) {
            return objectMapper.readValue(
                    path.toFile(),
                    new TypeReference<Map<String, Object>>() {
                    }
            );
        }
        throw new ResourceNotFoundException("No analytics results available yet. Run the analytics pipeline first.");
    }

    private Path resolveDatasetsDir() {
        String configured = appProperties.getDatasets().getDir();
        Path dir = Path.of(configured);
        if (!Files.isDirectory(dir) && "../datasets".equals(configured) && Files.isDirectory(Path.of("datasets"))) {
            return Path.of("datasets");
        }
        return dir;
    }

    private Path resolveResultsFile() {
        String resultsFile = appProperties.getAnalytics().getResultsFile();
        if (resultsFile == null || resultsFile.isEmpty()) {
            return null;
        }
        Path path = Path.of(resultsFile);
        if ("../python-pipeline/analytics/data/bharatair_results.json".equals(resultsFile)
                && !Files.exists(path)
                && !Files.isDirectory(Path.of("../python-pipeline"))
                && Files.isDirectory(Path.of("python-pipeline"))) {
            return Path.of("python-pipeline/analytics/data/bharatair_results.json");
        }
        return path;
    }
}
