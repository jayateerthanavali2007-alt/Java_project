package com.bharatair.controller;

import com.bharatair.dto.AdvisorRequest;
import com.bharatair.dto.AdvisorResponse;
import com.bharatair.service.TravelAdvisorService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/advisor")
public class AdvisorController {

    private final TravelAdvisorService travelAdvisorService;

    public AdvisorController(TravelAdvisorService travelAdvisorService) {
        this.travelAdvisorService = travelAdvisorService;
    }

    @PostMapping("/ask")
    public AdvisorResponse askTravelAdvisor(@Valid @RequestBody AdvisorRequest payload) {
        return travelAdvisorService.askTravelAdvisor(payload);
    }
}
