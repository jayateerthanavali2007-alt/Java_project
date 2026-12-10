package com.bharatair.controller;

import com.bharatair.service.PipelineCompatService;
import java.io.IOException;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Compatibility endpoints consumed by python-pipeline/analytics/api_connection.py.
 */
@RestController
public class PipelineCompatController {

    private final PipelineCompatService pipelineCompatService;

    public PipelineCompatController(PipelineCompatService pipelineCompatService) {
        this.pipelineCompatService = pipelineCompatService;
    }

    @GetMapping("/airfare-data")
    public Map<String, Object> getAirfareData() throws IOException {
        return pipelineCompatService.getAirfareData();
    }

    @PostMapping("/analytics/results")
    public Map<String, String> saveAnalyticsResults(@RequestBody Map<String, Object> payload) throws IOException {
        return pipelineCompatService.saveAnalyticsResults(payload);
    }

    @GetMapping("/analytics/results")
    public Map<String, Object> getAnalyticsResults() throws IOException {
        return pipelineCompatService.getAnalyticsResults();
    }
}
