package com.bharatair.controller;

import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.FlightAlternativesResponse;
import com.bharatair.dto.RouteRecommendationResponse;
import com.bharatair.service.RecommendationService;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/routes")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/{routeCode}/recommendations")
    public RouteRecommendationResponse getRouteRecommendations(
            @PathVariable String routeCode,
            @RequestParam(name = "travel_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate travelDate,
            @RequestParam(name = "current_fare", required = false)
            @Positive(message = "current_fare must be greater than 0") Integer currentFare
    ) {
        return recommendationService.computeRecommendations(routeCode, travelDate, currentFare);
    }

    @GetMapping("/{routeCode}/cheapest-dates")
    public CheapestDatesResponse getCheapestDates(
            @PathVariable String routeCode,
            @RequestParam(name = "start_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "end_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "selected_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate selectedDate
    ) {
        return recommendationService.computeCheapestDates(routeCode, startDate, endDate, selectedDate);
    }

    @GetMapping("/{routeCode}/alternatives")
    public FlightAlternativesResponse getFlightAlternatives(
            @PathVariable String routeCode,
            @RequestParam(name = "travel_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate travelDate,
            @RequestParam(name = "current_fare", required = false)
            @Positive(message = "current_fare must be greater than 0") Integer currentFare
    ) {
        return recommendationService.computeFlightAlternatives(routeCode, travelDate, currentFare);
    }
}
