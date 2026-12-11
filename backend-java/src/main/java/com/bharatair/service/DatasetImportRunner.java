package com.bharatair.service;

import com.bharatair.dto.ImportSummaryResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Explicit CLI trigger for importing scraped JSON datasets into Embedded H2 via JDBC.
 * Runs ONLY when `--import` is passed on the command line (never on normal startup).
 *
 * Examples:
 *   java -jar bharatair-backend.jar --import
 *   java -jar bharatair-backend.jar --import --dry-run --limit=10
 *   java -jar bharatair-backend.jar --import --file=india_airfare_index_2026-12-03.json --batch-size=500
 */
@Component
public class DatasetImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatasetImportRunner.class);

    private final DatasetImportService datasetImportService;

    public DatasetImportRunner(DatasetImportService datasetImportService) {
        this.datasetImportService = datasetImportService;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!isImportRequested(args)) {
            return;
        }

        boolean dryRun = isFlagEnabled(args, "dry-run");
        int batchSize = parsePositiveInt(args, "batch-size", 500);
        Integer limit = args.containsOption("limit") ? parsePositiveInt(args, "limit", 0) : null;
        if (limit != null && limit <= 0) {
            throw new IllegalArgumentException("--limit must be a positive integer.");
        }

        List<Path> targets;
        if (args.containsOption("file")) {
            List<String> values = args.getOptionValues("file");
            if (values == null || values.isEmpty() || values.get(0).isBlank()) {
                throw new IllegalArgumentException("--file requires a filename or path.");
            }
            Path requested = Path.of(values.get(0).trim());
            if (Files.isRegularFile(requested)) {
                targets = List.of(requested);
            } else {
                String fileName = requested.getFileName().toString();
                targets = datasetImportService.discoverJsonFiles().stream()
                        .filter(p -> p.getFileName().toString().equals(fileName))
                        .toList();
                if (targets.isEmpty()) {
                    throw new IllegalArgumentException("Dataset file not found: " + values.get(0));
                }
            }
        } else {
            targets = datasetImportService.discoverJsonFiles();
            if (targets.isEmpty()) {
                log.warn("No india_airfare_index_*.json dataset files discovered for --import.");
                return;
            }
        }

        log.info("Starting explicit CLI dataset import for {} file(s) (dryRun={}, batchSize={}, limit={})",
                targets.size(), dryRun, batchSize, limit);

        for (Path target : targets) {
            ImportSummaryResponse summary = datasetImportService.importDataset(target, batchSize, limit, dryRun);
            log.info("Imported {}: dryRun={}, routesProcessed={}, routesSkipped={}, dailyProcessed={}, dailySkipped={}, highlightsProcessed={}, highlightsSkipped={}",
                    summary.file(),
                    summary.dryRun(),
                    summary.routesProcessed(),
                    summary.routesSkipped(),
                    summary.dailyProcessed(),
                    summary.dailySkipped(),
                    summary.highlightsProcessed(),
                    summary.highlightsSkipped());
        }
    }

    private static boolean isImportRequested(ApplicationArguments args) {
        if (!args.containsOption("import")) {
            return false;
        }
        List<String> values = args.getOptionValues("import");
        if (values == null || values.isEmpty()) {
            return true;
        }
        return !"false".equalsIgnoreCase(values.get(0).trim());
    }

    private static boolean isFlagEnabled(ApplicationArguments args, String option) {
        if (!args.containsOption(option)) {
            return false;
        }
        List<String> values = args.getOptionValues(option);
        if (values == null || values.isEmpty()) {
            return true;
        }
        return !"false".equalsIgnoreCase(values.get(0).trim());
    }

    private static int parsePositiveInt(ApplicationArguments args, String option, int defaultValue) {
        if (!args.containsOption(option)) {
            return defaultValue;
        }
        List<String> values = args.getOptionValues(option);
        if (values == null || values.isEmpty() || values.get(0).isBlank()) {
            return defaultValue;
        }
        int parsed = Integer.parseInt(values.get(0).trim());
        if (parsed <= 0) {
            throw new IllegalArgumentException("--" + option + " must be greater than 0.");
        }
        return parsed;
    }
}
