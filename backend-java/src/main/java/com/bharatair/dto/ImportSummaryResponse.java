package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ImportSummaryResponse(
        @JsonProperty("file") String file,
        @JsonProperty("dry_run") boolean dryRun,
        @JsonProperty("routes_processed") int routesProcessed,
        @JsonProperty("routes_skipped") int routesSkipped,
        @JsonProperty("daily_processed") int dailyProcessed,
        @JsonProperty("daily_skipped") int dailySkipped,
        @JsonProperty("highlights_processed") int highlightsProcessed,
        @JsonProperty("highlights_skipped") int highlightsSkipped
) {
}
