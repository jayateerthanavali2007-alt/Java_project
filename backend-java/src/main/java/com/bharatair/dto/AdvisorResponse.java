package com.bharatair.dto;

import com.bharatair.dto.CheapestDatesResponse.CheapestDateDetail;
import com.bharatair.dto.CheapestDatesResponse.DateRangeDto;
import com.bharatair.dto.FlightAlternativesResponse.FlightAlternativeItem;
import com.bharatair.dto.RouteRecommendationResponse.BookOrWaitDto;
import com.bharatair.dto.RouteRecommendationResponse.DealCheckDto;
import com.bharatair.dto.RouteRecommendationResponse.FareContextDto;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record AdvisorResponse(
        @JsonProperty("question") String question,
        @JsonProperty("resolved_route") String resolvedRoute,
        @JsonProperty("route_found") boolean routeFound,
        @JsonProperty("travel_date") String travelDate,
        @JsonProperty("data_period") DateRangeDto dataPeriod,
        @JsonProperty("is_historical_only") boolean isHistoricalOnly,
        @JsonProperty("recommendation_summary") RecommendationSummaryDto recommendationSummary,
        @JsonProperty("supporting_data") AdvisorSupportingDataDto supportingData,
        @JsonProperty("explanation") String explanation,
        @JsonProperty("explanation_mode") String explanationMode,
        @JsonProperty("ai_configured") boolean aiConfigured,
        @JsonProperty("ai_used") boolean aiUsed,
        @JsonProperty("ai_provider") String aiProvider,
        @JsonProperty("ai_error") String aiError,
        @JsonProperty("setup_instructions") String setupInstructions
) {
    public record RecommendationSummaryDto(
            @JsonProperty("deal_recommendation") String dealRecommendation,
            @JsonProperty("book_recommendation") String bookRecommendation,
            @JsonProperty("book_display_message") String bookDisplayMessage,
            @JsonProperty("confidence") String confidence
    ) {
    }

    public record AdvisorSupportingDataDto(
            @JsonProperty("fare_context") FareContextDto fareContext,
            @JsonProperty("deal_check") DealCheckDto dealCheck,
            @JsonProperty("book_or_wait") BookOrWaitDto bookOrWait,
            @JsonProperty("cheapest_date") CheapestDateDetail cheapestDate,
            @JsonProperty("potential_savings_inr") Integer potentialSavingsInr,
            @JsonProperty("alternatives") List<FlightAlternativeItem> alternatives,
            @JsonProperty("budget_inr") Integer budgetInr,
            @JsonProperty("chart_series") List<ChartSeriesPoint> chartSeries
    ) {
    }

    public record ChartSeriesPoint(
            @JsonProperty("date") String date,
            @JsonProperty("shortDate") String shortDate,
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("min_inr") int minInr,
            @JsonProperty("mean_inr") double meanInr,
            @JsonProperty("max_inr") int maxInr
    ) {
    }
}
