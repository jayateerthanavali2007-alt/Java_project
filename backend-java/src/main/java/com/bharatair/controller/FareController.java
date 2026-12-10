package com.bharatair.controller;

import com.bharatair.dto.FareDtos.FareSearchItem;
import com.bharatair.dto.FareDtos.RouteComparisonItem;
import com.bharatair.service.RouteFareService;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api")
public class FareController {

    private final RouteFareService routeFareService;

    public FareController(RouteFareService routeFareService) {
        this.routeFareService = routeFareService;
    }

    @GetMapping("/fares/latest")
    public Object getLatestFares() {
        return routeFareService.getLatestFares();
    }

    @GetMapping("/fares/search")
    public List<FareSearchItem> searchFares(
            @RequestParam(required = false) @Size(min = 3, max = 3) String origin,
            @RequestParam(required = false) @Size(min = 3, max = 3) String destination,
            @RequestParam(name = "departure_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate departureDate
    ) {
        return routeFareService.searchFares(origin, destination, departureDate);
    }

    @GetMapping("/analytics/route-comparison")
    public List<RouteComparisonItem> routeComparison() {
        return routeFareService.getRouteComparison();
    }
}
