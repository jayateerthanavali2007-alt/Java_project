package com.bharatair.controller;

import com.bharatair.dto.RouteFaresResponse;
import com.bharatair.entity.RouteEntity;
import com.bharatair.service.RouteFareService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/routes")
public class RouteController {

    private final RouteFareService routeFareService;

    public RouteController(RouteFareService routeFareService) {
        this.routeFareService = routeFareService;
    }

    @GetMapping
    public List<RouteEntity> getRoutes() {
        return routeFareService.getAllRoutes();
    }

    @GetMapping("/{routeCode}/fares")
    public RouteFaresResponse getRouteFares(@PathVariable String routeCode) {
        return routeFareService.getRouteFares(routeCode);
    }
}
