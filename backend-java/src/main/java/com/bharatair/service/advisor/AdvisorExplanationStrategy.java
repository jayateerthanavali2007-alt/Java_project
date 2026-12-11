package com.bharatair.service.advisor;

import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.FlightAlternativesResponse;
import com.bharatair.dto.RouteRecommendationResponse;
import java.util.Map;

/**
 * Polymorphic strategy interface for generating natural-language travel advisor explanations.
 */
public interface AdvisorExplanationStrategy {

    boolean isAvailable();

    ExplanationResult explain(AdvisorContext context);

    record AdvisorContext(
            String question,
            String routeCode,
            RouteRecommendationResponse recommendations,
            CheapestDatesResponse cheapestDates,
            FlightAlternativesResponse alternatives,
            Integer budgetInr,
            Map<String, Object> serializedAnalytics
    ) {
    }

    record ExplanationResult(
            String text,
            String mode,
            boolean aiUsed,
            String aiProvider,
            String error
    ) {
    }
}
