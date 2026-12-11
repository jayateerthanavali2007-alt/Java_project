package com.bharatair.service;

import com.bharatair.config.AppProperties;
import com.bharatair.dto.AdvisorRequest;
import com.bharatair.dto.AdvisorResponse;
import com.bharatair.dto.AdvisorResponse.AdvisorSupportingDataDto;
import com.bharatair.dto.AdvisorResponse.ChartSeriesPoint;
import com.bharatair.dto.AdvisorResponse.RecommendationSummaryDto;
import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.CheapestDatesResponse.DateRangeDto;
import com.bharatair.dto.FlightAlternativesResponse;
import com.bharatair.dto.FlightAlternativesResponse.FlightAlternativeItem;
import com.bharatair.dto.RouteRecommendationResponse;
import com.bharatair.entity.DailyFareStatEntity;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.repository.FareStatsRepository;
import com.bharatair.service.advisor.AdvisorExplanationStrategy;
import com.bharatair.service.advisor.AdvisorExplanationStrategy.AdvisorContext;
import com.bharatair.service.advisor.AdvisorExplanationStrategy.ExplanationResult;
import com.bharatair.service.advisor.DeterministicAdvisorExplainer;
import com.bharatair.service.advisor.GroqAdvisorExplainer;
import com.bharatair.util.RouteParserUtil;
import com.bharatair.util.RouteParserUtil.RoutePair;
import com.bharatair.util.StatsMathUtil;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * BharatAir AI Travel Advisor: retrieves verified JDBC analytics and delegates explanation
 * generation polymorphically to {@link AdvisorExplanationStrategy} implementations.
 */
@Service
public class TravelAdvisorService {

    private final RecommendationService recommendationService;
    private final FareStatsRepository fareStatsRepository;
    private final AppProperties appProperties;
    private final GroqAdvisorExplainer groqAdvisorExplainer;
    private final DeterministicAdvisorExplainer deterministicAdvisorExplainer;

    public TravelAdvisorService(
            RecommendationService recommendationService,
            FareStatsRepository fareStatsRepository,
            AppProperties appProperties,
            GroqAdvisorExplainer groqAdvisorExplainer,
            DeterministicAdvisorExplainer deterministicAdvisorExplainer
    ) {
        this.recommendationService = recommendationService;
        this.fareStatsRepository = fareStatsRepository;
        this.appProperties = appProperties;
        this.groqAdvisorExplainer = groqAdvisorExplainer;
        this.deterministicAdvisorExplainer = deterministicAdvisorExplainer;
    }

    public AdvisorResponse askTravelAdvisor(AdvisorRequest request) {
        String question = request.question();
        RoutePair routePair = RouteParserUtil.extractRoute(
                question,
                request.resolvedOrigin(),
                request.resolvedDestination()
        );
        String routeCode = routePair.routeCode();

        Integer extractedAmt = RouteParserUtil.extractAmount(question);
        String qLower = question.toLowerCase(Locale.ROOT);
        Integer effBudget = request.budgetInr();
        Integer effFare = request.currentFare();

        if (extractedAmt != null) {
            if (qLower.contains("budget")
                    || qLower.contains("under")
                    || qLower.contains("below")
                    || qLower.contains("within")
                    || qLower.contains("alternative")) {
                if (effBudget == null) {
                    effBudget = extractedAmt;
                }
            } else if (effFare == null) {
                effFare = extractedAmt;
            }
        }

        RouteRecommendationResponse recs = null;
        CheapestDatesResponse cheapestDates = null;
        FlightAlternativesResponse alternatives = null;

        try {
            recs = recommendationService.computeRecommendations(routeCode, request.travelDate(), effFare);
            cheapestDates = recommendationService.computeCheapestDates(
                    routeCode,
                    request.startDate(),
                    request.endDate(),
                    request.travelDate()
            );
            Integer refForAlt = effBudget != null ? effBudget : effFare;
            alternatives = recommendationService.computeFlightAlternatives(routeCode, request.travelDate(), refForAlt);
        } catch (ResourceNotFoundException ignored) {
            // Unknown route returns 200 OK with route_found=false
        }

        List<ChartSeriesPoint> chartSeries = new ArrayList<>();
        if (recs != null) {
            List<DailyFareStatEntity> statsRows = fareStatsRepository.findByRouteIdOrdered(recs.route().routeId());
            for (DailyFareStatEntity row : statsRows) {
                String iso = row.departureDate().toString();
                chartSeries.add(new ChartSeriesPoint(
                        iso,
                        iso.length() >= 5 ? iso.substring(5) : iso,
                        row.flightCount(),
                        row.minInr() != null ? (int) Math.round(row.minInr()) : 0,
                        row.meanInr() != null ? StatsMathUtil.round2(row.meanInr()) : 0.0,
                        row.maxInr() != null ? (int) Math.round(row.maxInr()) : 0
                ));
            }
        }

        List<FlightAlternativeItem> allAlts = alternatives != null ? alternatives.alternatives() : List.of();
        List<FlightAlternativeItem> budgetMatches = List.of();
        if (effBudget != null && !allAlts.isEmpty()) {
            Integer finalBudget = effBudget;
            budgetMatches = allAlts.stream()
                    .filter(a -> a.fareInr() <= finalBudget)
                    .toList();
        }

        List<FlightAlternativeItem> contextAlts = effBudget != null ? budgetMatches : allAlts;
        if (contextAlts.size() > 4) {
            contextAlts = contextAlts.subList(0, 4);
        }

        Map<String, Object> contextPayload = new LinkedHashMap<>();
        contextPayload.put("route_code", routeCode);
        contextPayload.put("travel_date", recs != null ? recs.travelDate()
                : (request.travelDate() != null ? request.travelDate().toString() : null));
        contextPayload.put("budget_inr", effBudget);
        contextPayload.put("fare_context", recs != null ? recs.fareContext() : null);
        contextPayload.put("deal_check", recs != null ? recs.dealCheck() : null);
        contextPayload.put("book_or_wait", recs != null ? recs.bookOrWait() : null);
        contextPayload.put("cheapest_date", cheapestDates != null ? cheapestDates.cheapestDate() : null);
        contextPayload.put("requested_range", cheapestDates != null ? cheapestDates.requestedRange() : null);
        contextPayload.put("potential_savings_inr", cheapestDates != null ? cheapestDates.potentialSavingsInr() : null);
        contextPayload.put("alternatives", contextAlts);

        AdvisorContext context = new AdvisorContext(
                question, routeCode, recs, cheapestDates, alternatives, effBudget, contextPayload
        );

        boolean aiConfigured = groqAdvisorExplainer.isAvailable();
        String groqError = null;
        ExplanationResult chosen = null;

        for (AdvisorExplanationStrategy strategy : List.of(groqAdvisorExplainer, deterministicAdvisorExplainer)) {
            if (!strategy.isAvailable()) {
                continue;
            }
            ExplanationResult candidate = strategy.explain(context);
            if (candidate.text() != null && !candidate.text().isBlank()) {
                chosen = candidate;
                break;
            }
            if (candidate.error() != null) {
                groqError = candidate.error();
            }
        }
        if (chosen == null) {
            chosen = deterministicAdvisorExplainer.explain(context);
        }

        String resolvedTravelDate = recs != null ? recs.travelDate()
                : (request.travelDate() != null ? request.travelDate().toString() : null);
        DateRangeDto dataPeriod = cheapestDates != null ? cheapestDates.availableRange() : null;

        RecommendationSummaryDto summaryDto = new RecommendationSummaryDto(
                recs != null ? recs.dealCheck().recommendation() : "Not Enough Data",
                recs != null ? recs.bookOrWait().recommendation() : "Price Uncertain",
                recs != null ? recs.bookOrWait().displayMessage() : "Not enough data to recommend.",
                recs != null ? recs.bookOrWait().confidence() : "Low"
        );

        List<FlightAlternativeItem> returnedAlts;
        if (effBudget != null) {
            returnedAlts = budgetMatches;
        } else {
            returnedAlts = allAlts.size() > 5 ? allAlts.subList(0, 5) : allAlts;
        }

        AdvisorSupportingDataDto supportingData = new AdvisorSupportingDataDto(
                recs != null ? recs.fareContext() : null,
                recs != null ? recs.dealCheck() : null,
                recs != null ? recs.bookOrWait() : null,
                cheapestDates != null ? cheapestDates.cheapestDate() : null,
                cheapestDates != null ? cheapestDates.potentialSavingsInr() : null,
                returnedAlts,
                effBudget,
                chartSeries
        );

        String setupInstructions = aiConfigured
                ? null
                : "Optional LLM setup: set GROQ_API_KEY in backend environment variables (and optionally GROQ_MODEL, default llama-3.1-8b-instant). All fare calculations and demo explanations continue working via Java + JDBC.";

        return new AdvisorResponse(
                question,
                routeCode,
                recs != null,
                resolvedTravelDate,
                dataPeriod,
                true,
                summaryDto,
                supportingData,
                chosen.text(),
                chosen.mode(),
                aiConfigured,
                chosen.aiUsed(),
                aiConfigured ? "Groq (" + appProperties.getGroq().getModel() + ")" : null,
                groqError,
                setupInstructions
        );
    }
}
