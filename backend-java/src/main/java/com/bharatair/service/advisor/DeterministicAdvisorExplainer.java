package com.bharatair.service.advisor;

import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.CheapestDatesResponse.CheapestDateDetail;
import com.bharatair.dto.FlightAlternativesResponse;
import com.bharatair.dto.FlightAlternativesResponse.FlightAlternativeItem;
import com.bharatair.dto.RouteRecommendationResponse;
import com.bharatair.dto.RouteRecommendationResponse.BookOrWaitDto;
import com.bharatair.dto.RouteRecommendationResponse.DealCheckDto;
import com.bharatair.dto.RouteRecommendationResponse.FareContextDto;
import com.bharatair.util.StatsMathUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Deterministic Java-grounded explanation strategy using verified JDBC analytics.
 */
@Component
public class DeterministicAdvisorExplainer extends AbstractAdvisorExplainer {

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    protected ExplanationResult generateExplanation(AdvisorContext context) {
        String explanation = buildExplanation(
                context.question(),
                context.routeCode(),
                context.recommendations(),
                context.cheapestDates(),
                context.alternatives(),
                context.budgetInr()
        );
        return new ExplanationResult(explanation, "deterministic_java_fallback", false, null, null);
    }

    private String buildExplanation(
            String question,
            String routeCode,
            RouteRecommendationResponse recs,
            CheapestDatesResponse cheapestDates,
            FlightAlternativesResponse alternatives,
            Integer budgetInr
    ) {
        if (recs == null || recs.dealCheck().observationDays() == 0) {
            return "No sufficient historical fare records were found in the database for route " + routeCode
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

        parts.add("Note: All figures come from historical database records and do not guarantee future prices or live airline availability.");
        return String.join(" ", parts);
    }
}
