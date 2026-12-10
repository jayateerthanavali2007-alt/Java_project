package com.bharatair.service;

import com.bharatair.config.AppProperties;
import com.bharatair.dto.AdvisorRequest;
import com.bharatair.dto.AdvisorResponse;
import com.bharatair.dto.AdvisorResponse.AdvisorSupportingDataDto;
import com.bharatair.dto.AdvisorResponse.ChartSeriesPoint;
import com.bharatair.dto.AdvisorResponse.RecommendationSummaryDto;
import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.CheapestDatesResponse.CheapestDateDetail;
import com.bharatair.dto.CheapestDatesResponse.DateRangeDto;
import com.bharatair.dto.FlightAlternativesResponse;
import com.bharatair.dto.FlightAlternativesResponse.FlightAlternativeItem;
import com.bharatair.dto.RouteRecommendationResponse;
import com.bharatair.dto.RouteRecommendationResponse.BookOrWaitDto;
import com.bharatair.dto.RouteRecommendationResponse.DealCheckDto;
import com.bharatair.dto.RouteRecommendationResponse.FareContextDto;
import com.bharatair.entity.DailyFareStatEntity;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.repository.FareStatsRepository;
import com.bharatair.service.GroqClientService.GroqResult;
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
 * BharatAir AI Travel Advisor: retrieves verified MySQL analytics and explains them
 * via Groq LLM or a deterministic grounded summary. Ported from backend/advisor.py.
 */
@Service
public class TravelAdvisorService {

    private final RecommendationService recommendationService;
    private final FareStatsRepository fareStatsRepository;
    private final GroqClientService groqClientService;
    private final AppProperties appProperties;

    public TravelAdvisorService(
            RecommendationService recommendationService,
            FareStatsRepository fareStatsRepository,
            GroqClientService groqClientService,
            AppProperties appProperties
    ) {
        this.recommendationService = recommendationService;
        this.fareStatsRepository = fareStatsRepository;
        this.groqClientService = groqClientService;
        this.appProperties = appProperties;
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
            // Mirror advisor.py: unknown route returns 200 OK with route_found=false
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

        boolean aiConfigured = !appProperties.getGroq().getApiKey().isEmpty();
        GroqResult groqResult = aiConfigured ? groqClientService.explainAnalytics(question, contextPayload) : new GroqResult(null, null);

        String explanation;
        String explanationMode;
        if (groqResult.text() != null && !groqResult.text().isBlank()) {
            explanation = groqResult.text();
            explanationMode = "groq_llm";
        } else {
            explanation = buildDeterministicExplanation(question, routeCode, recs, cheapestDates, alternatives, effBudget);
            explanationMode = "deterministic_java_fallback";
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

        boolean aiUsed = groqResult.text() != null && !groqResult.text().isBlank();
        String setupInstructions = aiConfigured
                ? null
                : "Optional LLM setup: set GROQ_API_KEY in backend environment variables (and optionally GROQ_MODEL, default llama-3.1-8b-instant). All fare calculations and demo explanations continue working via Java + MySQL.";

        return new AdvisorResponse(
                question,
                routeCode,
                recs != null,
                resolvedTravelDate,
                dataPeriod,
                true,
                summaryDto,
                supportingData,
                explanation,
                explanationMode,
                aiConfigured,
                aiUsed,
                aiConfigured ? "Groq (" + appProperties.getGroq().getModel() + ")" : null,
                groqResult.error(),
                setupInstructions
        );
    }

    private String buildDeterministicExplanation(
            String question,
            String routeCode,
            RouteRecommendationResponse recs,
            CheapestDatesResponse cheapestDates,
            FlightAlternativesResponse alternatives,
            Integer budgetInr
    ) {
        if (recs == null || recs.dealCheck().observationDays() == 0) {
            return "No sufficient historical fare records were found in Railway MySQL for route " + routeCode
                    + ". Cannot give a reliable recommendation without observed fare data.";
        }

        DealCheckDto deal = recs.dealCheck();
        BookOrWaitDto book = recs.bookOrWait();
        FareContextDto ctx = recs.fareContext();
        String qLower = question.toLowerCase(Locale.ROOT);
        List<String> parts = new ArrayList<>();

        double evalFare = ctx.currentFareInr() != null ? ctx.currentFareInr() : 0.0;
        parts.add(String.format(
                Locale.US,
                "For %s on %s (historical dataset period: %s), the evaluated fare is ₹%s (%s).",
                routeCode,
                recs.travelDate(),
                deal.comparisonPeriod(),
                StatsMathUtil.formatCommaInt(evalFare),
                ctx.isLiveAirlineQuote()
                        ? "user-entered quote"
                        : "recorded dataset lowest fare — historical snapshot, not a live airline quote"
        ));

        if ("Not Enough Data".equals(deal.recommendation())
                || "Not enough data to recommend.".equals(book.displayMessage())) {
            parts.add(String.format(
                    Locale.US,
                    "There is not enough historical data (%d valid days, %d observed flights) to make a confident deal or timing recommendation.",
                    deal.observationDays(),
                    deal.observationFlights()
            ));
        } else {
            double pct = deal.percentageDifference() != null ? deal.percentageDifference() : 0.0;
            double typ = deal.typicalFareInr() != null ? deal.typicalFareInr() : 0.0;
            parts.add(String.format(
                    Locale.US,
                    "Deal check: %s (%+.1f%% vs typical fare ₹%s across %d comparable days and %d flights).",
                    deal.recommendation(),
                    pct,
                    StatsMathUtil.formatCommaInt(typ),
                    deal.observationDays(),
                    deal.observationFlights()
            ));
            parts.add(String.format(
                    Locale.US,
                    "Booking timing: %s (%s confidence). %s",
                    book.recommendation(),
                    book.confidence(),
                    book.reason()
            ));
        }

        if (cheapestDates != null
                && cheapestDates.cheapestDate() != null
                && (qLower.contains("cheap") || qLower.contains("date") || qLower.contains("range"))) {
            CheapestDateDetail ch = cheapestDates.cheapestDate();
            int potSavings = cheapestDates.potentialSavingsInr() != null ? cheapestDates.potentialSavingsInr() : 0;
            parts.add(String.format(
                    Locale.US,
                    "Cheapest recorded date in range (%s to %s): %s (%s) at ₹%s (%s) — potential savings of ₹%s vs %s.",
                    cheapestDates.requestedRange().startDate(),
                    cheapestDates.requestedRange().endDate(),
                    ch.date(),
                    ch.weekday(),
                    StatsMathUtil.formatCommaInt(ch.fareInr()),
                    ch.airline() != null ? ch.airline() : "recorded carrier",
                    StatsMathUtil.formatCommaInt(potSavings),
                    cheapestDates.selectedDate()
            ));
        }

        if (alternatives != null) {
            List<FlightAlternativeItem> alts = alternatives.alternatives();
            if (budgetInr != null) {
                List<FlightAlternativeItem> budgetAlts = alts.stream()
                        .filter(a -> a.fareInr() <= budgetInr)
                        .toList();
                if (!budgetAlts.isEmpty()) {
                    FlightAlternativeItem best = budgetAlts.get(0);
                    parts.add(String.format(
                            Locale.US,
                            "Best alternative within your ₹%s budget: %s (%s) on %s at ₹%s (saves ₹%s).",
                            StatsMathUtil.formatCommaInt(budgetInr),
                            best.airline(),
                            best.flightNumber(),
                            best.travelDate(),
                            StatsMathUtil.formatCommaInt(best.fareInr()),
                            StatsMathUtil.formatCommaInt(best.potentialSavingsInr())
                    ));
                } else if (qLower.contains("budget") || qLower.contains("alternative")) {
                    parts.add(String.format(
                            Locale.US,
                            "No recorded historical alternatives on %s were found at or below ₹%s.",
                            routeCode,
                            StatsMathUtil.formatCommaInt(budgetInr)
                    ));
                }
            } else if (!alts.isEmpty()
                    && (qLower.contains("alternative") || qLower.contains("save") || qLower.contains("expensive"))) {
                FlightAlternativeItem best = alts.get(0);
                parts.add(String.format(
                        Locale.US,
                        "Cheapest recorded alternative: %s (%s) on %s at ₹%s, saving ₹%s (%.1f%%).",
                        best.airline(),
                        best.flightNumber(),
                        best.travelDate(),
                        StatsMathUtil.formatCommaInt(best.fareInr()),
                        StatsMathUtil.formatCommaInt(best.potentialSavingsInr()),
                        best.potentialSavingsPct()
                ));
            }
        }

        parts.add("Note: All figures come from historical MySQL records and do not guarantee future prices or live airline availability.");
        return String.join(" ", parts);
    }
}
