package com.bharatair.controller;

import com.bharatair.dto.AirfareIndexResponse;
import com.bharatair.dto.AirfareIndexResponse.AirfareIndexHistoryResponse;
import com.bharatair.service.AirfareIndexService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/index")
public class IndexController {

    private final AirfareIndexService airfareIndexService;

    public IndexController(AirfareIndexService airfareIndexService) {
        this.airfareIndexService = airfareIndexService;
    }

    @GetMapping
    public AirfareIndexResponse getAirfareIndex() {
        return airfareIndexService.computeAirfareIndex();
    }

    @GetMapping("/history")
    public AirfareIndexHistoryResponse getAirfareIndexHistory() {
        return airfareIndexService.computeAirfareIndexHistory();
    }
}
