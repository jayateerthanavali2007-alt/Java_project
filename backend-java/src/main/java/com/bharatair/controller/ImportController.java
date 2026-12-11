package com.bharatair.controller;

import com.bharatair.config.AppProperties;
import com.bharatair.dto.AlertResponse.AlertCheckSummaryResponse;
import com.bharatair.dto.ImportSummaryResponse;
import com.bharatair.exception.BadRequestException;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.service.AlertService;
import com.bharatair.service.DatasetImportService;
import com.bharatair.service.DatasetImportService.DatasetSource;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Explicit on-demand REST endpoints for importing scraped airfare JSON files into Embedded H2 via JDBC.
 * Imports never execute automatically on server startup.
 */
@Validated
@RestController
@RequestMapping("/api/import")
public class ImportController {

    private final DatasetImportService datasetImportService;
    private final AlertService alertService;
    private final AppProperties appProperties;

    public ImportController(
            DatasetImportService datasetImportService,
            AlertService alertService,
            AppProperties appProperties
    ) {
        this.datasetImportService = datasetImportService;
        this.alertService = alertService;
        this.appProperties = appProperties;
    }

    @GetMapping("/files")
    public Map<String, Object> listAvailableDatasets() throws IOException {
        List<String> files = datasetImportService.discoverDatasetSources().stream()
                .map(DatasetSource::fileName)
                .toList();
        return Map.of(
                "datasets_dir", appProperties.getDatasets().getDir(),
                "count", files.size(),
                "files", files
        );
    }

    @PostMapping
    public Map<String, Object> runImport(
            @RequestParam(value = "file", required = false) String file,
            @RequestParam(value = "batch_size", defaultValue = "500")
            @Min(value = 1, message = "batch_size must be at least 1")
            @Max(value = 5000, message = "batch_size must be <= 5000")
            int batchSize,
            @RequestParam(value = "limit", required = false)
            @Positive(message = "limit must be greater than 0")
            Integer limit,
            @RequestParam(value = "dry_run", defaultValue = "false") boolean dryRun,
            @RequestParam(value = "check_alerts", defaultValue = "false") boolean checkAlerts
    ) throws IOException {
        List<DatasetSource> discovered = datasetImportService.discoverDatasetSources();
        List<DatasetSource> targets;

        if (file != null && !file.isBlank()) {
            String requestedName = file.trim();
            if (requestedName.contains("/") || requestedName.contains("\\") || requestedName.contains("..")) {
                throw new BadRequestException("file must be a dataset filename without path separators.");
            }
            DatasetSource matched = discovered.stream()
                    .filter(s -> s.fileName().equals(requestedName))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Dataset file not found: " + requestedName));
            targets = List.of(matched);
        } else {
            if (discovered.isEmpty()) {
                throw new ResourceNotFoundException("No india_airfare_index_*.json dataset files found.");
            }
            targets = discovered;
        }

        List<ImportSummaryResponse> summaries = new ArrayList<>(targets.size());
        for (DatasetSource target : targets) {
            summaries.add(datasetImportService.importDataset(target, batchSize, limit, dryRun));
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", dryRun ? "dry_run_completed" : "completed");
        response.put("dry_run", dryRun);
        response.put("files_processed", summaries.size());
        response.put("results", summaries);

        if (!dryRun && checkAlerts) {
            AlertCheckSummaryResponse alertSummary = alertService.checkPriceAlerts();
            response.put("alert_check", alertSummary);
        }

        return response;
    }
}
