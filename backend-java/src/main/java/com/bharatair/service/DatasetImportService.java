package com.bharatair.service;

import com.bharatair.config.AppProperties;
import com.bharatair.dto.ImportSummaryResponse;
import com.bharatair.repository.ImportRepository;
import com.bharatair.repository.ImportRepository.DailyUpsertRow;
import com.bharatair.repository.ImportRepository.HighlightUpsertRow;
import com.bharatair.repository.ImportRepository.RouteUpsertRow;
import com.bharatair.util.ValidationUtil;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

/**
 * Streaming JSON dataset validator and batch JDBC H2 upserter.
 * Java replacement for backend/import_json.py using Jackson JsonParser + JDBC batchUpdate.
 */
@Service
public class DatasetImportService {

    private static final Logger log = LoggerFactory.getLogger(DatasetImportService.class);

    private final ImportRepository importRepository;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    public DatasetImportService(
            ImportRepository importRepository,
            ObjectMapper objectMapper,
            AppProperties appProperties
    ) {
        this.importRepository = importRepository;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
    }

    public List<Path> discoverJsonFiles() throws IOException {
        Set<Path> seen = new LinkedHashSet<>();
        String configuredDir = appProperties.getDatasets().getDir();
        List<Path> candidateDirs = new ArrayList<>(List.of(Path.of(configuredDir), Path.of(".")));
        if ("../datasets".equals(configuredDir) && !Files.isDirectory(Path.of(configuredDir))) {
            candidateDirs.add(Path.of("datasets"));
        }
        for (Path dir : candidateDirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(Files::isRegularFile)
                        .filter(p -> {
                            String name = p.getFileName().toString();
                            return name.startsWith("india_airfare_index_") && name.endsWith(".json");
                        })
                        .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                        .forEach(p -> seen.add(p.toAbsolutePath().normalize()));
            }
        }
        return seen.stream()
                .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                .toList();
    }

    public List<DatasetSource> discoverDatasetSources() throws IOException {
        Map<String, DatasetSource> byName = new LinkedHashMap<>();
        for (Path path : discoverJsonFiles()) {
            String name = path.getFileName().toString();
            byName.put(name, new DatasetSource(name, path, null));
        }
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        for (Resource resource : resolver.getResources("classpath*:datasets/india_airfare_index_*.json")) {
            String name = resource.getFilename();
            if (name != null && resource.exists() && !byName.containsKey(name)) {
                byName.put(name, new DatasetSource(name, null, resource));
            }
        }
        return byName.values().stream()
                .sorted(Comparator.comparing(DatasetSource::fileName))
                .toList();
    }

    public ImportSummaryResponse importDataset(DatasetSource source, int batchSize, Integer limit, boolean dryRun) throws IOException {
        if (source.filePath() != null) {
            return importDataset(source.filePath(), batchSize, limit, dryRun);
        }
        try (InputStream stream = source.openStream()) {
            return importDataset(stream, source.fileName(), batchSize, limit, dryRun);
        }
    }

    public ImportSummaryResponse importDataset(Path jsonPath, int batchSize, Integer limit, boolean dryRun) throws IOException {
        if (!Files.exists(jsonPath)) {
            throw new IllegalArgumentException("JSON file not found: " + jsonPath);
        }
        try (InputStream stream = Files.newInputStream(jsonPath)) {
            return importDataset(stream, jsonPath.getFileName().toString(), batchSize, limit, dryRun);
        }
    }

    public ImportSummaryResponse importDataset(
            InputStream inputStream,
            String sourceName,
            int batchSize,
            Integer limit,
            boolean dryRun
    ) throws IOException {
        log.info("Streaming JSON dataset: {}", sourceName);

        int routesProcessed = 0;
        int routesSkipped = 0;
        int dailyProcessed = 0;
        int dailySkipped = 0;
        int highlightsProcessed = 0;
        int highlightsSkipped = 0;

        Map<String, Long> routeIdCache = dryRun ? Map.of() : importRepository.fetchRouteIdMap();
        List<PendingRoute> pendingRoutes = new ArrayList<>();
        List<DailyUpsertRow> dailyBatch = new ArrayList<>();
        List<HighlightUpsertRow> highlightBatch = new ArrayList<>();

        try (JsonParser parser = objectMapper.getFactory().createParser(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw new IllegalArgumentException(sourceName + ": JSON root must be an object keyed by route code.");
            }

            int seenIdx = 0;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String routeCode = parser.currentName();
                parser.nextToken();
                JsonNode routePayload = objectMapper.readTree(parser);
                seenIdx++;

                if (limit != null && seenIdx > limit) {
                    break;
                }

                RouteUpsertRow routeRow = validateRoute(routeCode, routePayload);
                if (routeRow == null) {
                    routesSkipped++;
                    continue;
                }

                pendingRoutes.add(new PendingRoute(routeRow, routePayload));
                if (pendingRoutes.size() >= 50) {
                    ChunkCounts counts = processRouteChunk(
                            pendingRoutes, routeIdCache, dailyBatch, highlightBatch, batchSize, dryRun
                    );
                    routesProcessed += counts.routesProcessed();
                    dailyProcessed += counts.dailyProcessed();
                    dailySkipped += counts.dailySkipped();
                    highlightsProcessed += counts.highlightsProcessed();
                    highlightsSkipped += counts.highlightsSkipped();
                }
            }
        }

        if (!pendingRoutes.isEmpty()) {
            ChunkCounts counts = processRouteChunk(
                    pendingRoutes, routeIdCache, dailyBatch, highlightBatch, batchSize, dryRun
            );
            routesProcessed += counts.routesProcessed();
            dailyProcessed += counts.dailyProcessed();
            dailySkipped += counts.dailySkipped();
            highlightsProcessed += counts.highlightsProcessed();
            highlightsSkipped += counts.highlightsSkipped();
        }

        if (!dryRun) {
            flushBatches(dailyBatch, highlightBatch);
        }

        return new ImportSummaryResponse(
                sourceName,
                dryRun,
                routesProcessed,
                routesSkipped,
                dailyProcessed,
                dailySkipped,
                highlightsProcessed,
                highlightsSkipped
        );
    }

    public record DatasetSource(String fileName, Path filePath, Resource resource) {
        public InputStream openStream() throws IOException {
            if (filePath != null) {
                return Files.newInputStream(filePath);
            }
            if (resource != null) {
                return resource.getInputStream();
            }
            throw new IOException("No file path or classpath resource available for " + fileName);
        }
    }

    private ChunkCounts processRouteChunk(
            List<PendingRoute> pendingRoutes,
            Map<String, Long> routeIdCache,
            List<DailyUpsertRow> dailyBatch,
            List<HighlightUpsertRow> highlightBatch,
            int batchSize,
            boolean dryRun
    ) {
        if (pendingRoutes.isEmpty()) {
            return new ChunkCounts(0, 0, 0, 0, 0);
        }

        if (!dryRun) {
            List<RouteUpsertRow> routeRows = pendingRoutes.stream().map(PendingRoute::route).toList();
            importRepository.upsertRoutesBatch(routeRows);
            List<String> missingCodes = routeRows.stream()
                    .map(RouteUpsertRow::routeCode)
                    .filter(code -> !routeIdCache.containsKey(code))
                    .toList();
            if (!missingCodes.isEmpty()) {
                routeIdCache.putAll(importRepository.fetchRouteIdsByCodes(missingCodes));
            }
        }

        int routesProcessed = 0;
        int dailyProcessed = 0;
        int dailySkipped = 0;
        int highlightsProcessed = 0;
        int highlightsSkipped = 0;

        for (PendingRoute pending : pendingRoutes) {
            RouteUpsertRow r = pending.route();
            long routeId = routeIdCache.getOrDefault(r.routeCode(), 0L);
            routesProcessed++;

            JsonNode datesMap = pending.payload().get("dates");
            if (datesMap == null || !datesMap.isObject()) {
                continue;
            }

            var fields = datesMap.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                ValidatedDaily daily = validateDailyStat(entry.getKey(), entry.getValue());
                if (daily == null) {
                    dailySkipped++;
                    continue;
                }
                dailyBatch.add(new DailyUpsertRow(
                        routeId,
                        daily.depDate(),
                        daily.flightCount(),
                        daily.meanInr(),
                        daily.medianInr(),
                        daily.modeInr(),
                        daily.stdDevInr(),
                        daily.varianceInr(),
                        daily.iqrInr(),
                        daily.minInr(),
                        daily.maxInr()
                ));
                dailyProcessed++;

                for (String hType : List.of("cheapest", "highest")) {
                    JsonNode rawFlight = entry.getValue().get(hType + "_flight");
                    if (rawFlight == null || rawFlight.isNull()) {
                        continue;
                    }
                    HighlightUpsertRow cleaned = validateHighlight(
                            routeId,
                            daily.depDate(),
                            hType,
                            rawFlight,
                            r.originAirport(),
                            r.destinationAirport()
                    );
                    if (cleaned == null) {
                        highlightsSkipped++;
                        continue;
                    }
                    highlightBatch.add(cleaned);
                    highlightsProcessed++;
                }

                if (!dryRun && (dailyBatch.size() >= batchSize || highlightBatch.size() >= batchSize)) {
                    flushBatches(dailyBatch, highlightBatch);
                }
            }
        }

        pendingRoutes.clear();
        return new ChunkCounts(routesProcessed, dailyProcessed, dailySkipped, highlightsProcessed, highlightsSkipped);
    }

    private void flushBatches(List<DailyUpsertRow> dailyBatch, List<HighlightUpsertRow> highlightBatch) {
        if (!dailyBatch.isEmpty()) {
            importRepository.upsertDailyStatsBatch(dailyBatch);
            dailyBatch.clear();
        }
        if (!highlightBatch.isEmpty()) {
            importRepository.upsertHighlightsBatch(highlightBatch);
            highlightBatch.clear();
        }
    }

    public static RouteUpsertRow validateRoute(String routeCode, JsonNode route) {
        if (routeCode == null || route == null || !route.isObject()) {
            return null;
        }
        String code = routeCode.trim().toUpperCase(Locale.ROOT);
        if (!ValidationUtil.isValidRouteCode(code)) {
            return null;
        }

        String origin = ValidationUtil.cleanText(textOrNull(route.get("origin")), "", 10).toUpperCase(Locale.ROOT);
        String destination = ValidationUtil.cleanText(textOrNull(route.get("destination")), "", 10).toUpperCase(Locale.ROOT);
        if (origin.length() != 3 || destination.length() != 3 || origin.equals(destination)) {
            return null;
        }
        if (!(origin + "-" + destination).equals(code)) {
            return null;
        }

        String originAirport = ValidationUtil.cleanText(textOrNull(route.get("from_airport")), origin, 150);
        String destAirport = ValidationUtil.cleanText(textOrNull(route.get("to_airport")), destination, 150);
        return new RouteUpsertRow(code, origin, originAirport, destination, destAirport);
    }

    public static ValidatedDaily validateDailyStat(String dateText, JsonNode daily) {
        if (daily == null || !daily.isObject()) {
            return null;
        }
        LocalDate depDate = ValidationUtil.parseDate(dateText);
        if (depDate == null) {
            return null;
        }
        JsonNode stats = daily.get("stats");
        if (stats == null || !stats.isObject()) {
            return null;
        }

        Integer flightCount = ValidationUtil.cleanInt(nodeValue(stats.get("flight_count")), 0);
        if (flightCount == null) {
            return null;
        }
        if (flightCount == 0) {
            return new ValidatedDaily(depDate, 0, null, null, null, null, null, null, null, null);
        }

        Double meanInr = ValidationUtil.cleanDouble(nodeValue(stats.get("mean_inr")), 1.0);
        Double medianInr = ValidationUtil.cleanDouble(nodeValue(stats.get("median_inr")), 1.0);
        Integer modeInr = ValidationUtil.cleanInt(nodeValue(stats.get("mode_inr")), 1);
        Integer minInr = ValidationUtil.cleanInt(nodeValue(stats.get("min_inr")), 1);
        Integer maxInr = ValidationUtil.cleanInt(nodeValue(stats.get("max_inr")), 1);

        if (minInr != null && maxInr != null && minInr > maxInr) {
            int tmp = minInr;
            minInr = maxInr;
            maxInr = tmp;
        }
        if (meanInr == null && medianInr == null && minInr == null) {
            return null;
        }

        return new ValidatedDaily(
                depDate,
                flightCount,
                meanInr,
                medianInr,
                modeInr,
                ValidationUtil.cleanDouble(nodeValue(stats.get("std_dev_inr")), 0.0),
                ValidationUtil.cleanDouble(nodeValue(stats.get("variance_inr")), 0.0),
                ValidationUtil.cleanDouble(nodeValue(stats.get("iqr_inr")), 0.0),
                minInr,
                maxInr
        );
    }

    public static HighlightUpsertRow validateHighlight(
            long routeId,
            LocalDate depDate,
            String highlightType,
            JsonNode flight,
            String originAirport,
            String destAirport
    ) {
        if (flight == null || !flight.isObject()) {
            return null;
        }
        String airline = ValidationUtil.cleanText(textOrNull(flight.get("airline")), "", 100);
        Integer fareInr = ValidationUtil.cleanInt(nodeValue(flight.get("fare_inr")), 1);
        if (airline.isEmpty() || fareInr == null) {
            return null;
        }

        Integer duration = ValidationUtil.cleanInt(nodeValue(flight.get("duration_min")), 0);
        return new HighlightUpsertRow(
                routeId,
                depDate,
                highlightType,
                airline,
                ValidationUtil.cleanText(textOrNull(flight.get("flight_number")), "Unknown", 20),
                ValidationUtil.cleanText(textOrNull(flight.get("aircraft_model")), "Unknown", 120),
                ValidationUtil.cleanText(textOrNull(flight.get("from_airport")), originAirport, 150),
                ValidationUtil.cleanText(textOrNull(flight.get("to_airport")), destAirport, 150),
                fareInr,
                ValidationUtil.cleanInt(nodeValue(flight.get("co2_kg")), 1),
                ValidationUtil.parseDateTime(textOrNull(flight.get("departure_time"))),
                ValidationUtil.parseDateTime(textOrNull(flight.get("arrival_time"))),
                duration != null ? duration : 0
        );
    }

    private static String textOrNull(JsonNode node) {
        return node == null || node.isNull() ? null : node.asText();
    }

    private static Object nodeValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        return node.asText();
    }

    private record PendingRoute(RouteUpsertRow route, JsonNode payload) {
    }

    private record ChunkCounts(
            int routesProcessed,
            int dailyProcessed,
            int dailySkipped,
            int highlightsProcessed,
            int highlightsSkipped
    ) {
    }

    public record ValidatedDaily(
            LocalDate depDate,
            int flightCount,
            Double meanInr,
            Double medianInr,
            Integer modeInr,
            Double stdDevInr,
            Double varianceInr,
            Double iqrInr,
            Integer minInr,
            Integer maxInr
    ) {
    }
}
