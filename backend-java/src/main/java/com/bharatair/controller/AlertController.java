package com.bharatair.controller;

import com.bharatair.dto.AlertResponse;
import com.bharatair.dto.AlertResponse.AlertCheckSummaryResponse;
import com.bharatair.dto.CreateAlertRequest;
import com.bharatair.dto.UpdateAlertRequest;
import com.bharatair.service.AlertService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for price drop alerts consumed by frontend/src/services/api.js.
 */
@Validated
@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    public List<AlertResponse> listAlerts(
            @RequestParam("client_id")
            @NotBlank(message = "client_id is required")
            @Size(min = 8, max = 64, message = "client_id must be between 8 and 64 characters")
            String clientId,
            @RequestParam(value = "email", required = false) String email
    ) {
        return alertService.listPriceAlerts(clientId, email);
    }

    @PostMapping
    public ResponseEntity<AlertResponse> createAlert(@Valid @RequestBody CreateAlertRequest request) {
        AlertResponse created = alertService.createPriceAlert(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{alertId}")
    public AlertResponse updateAlertStatus(
            @PathVariable @Positive(message = "alertId must be greater than 0") long alertId,
            @Valid @RequestBody UpdateAlertRequest request
    ) {
        return alertService.updateAlertStatus(alertId, request.clientId(), request.isActive());
    }

    @DeleteMapping("/{alertId}")
    public Map<String, Object> deleteAlert(
            @PathVariable @Positive(message = "alertId must be greater than 0") long alertId,
            @RequestParam("client_id")
            @NotBlank(message = "client_id is required")
            @Size(min = 8, max = 64, message = "client_id must be between 8 and 64 characters")
            String clientId
    ) {
        alertService.deletePriceAlert(alertId, clientId);
        return Map.of(
                "status", "deleted",
                "alert_id", alertId
        );
    }

    @PostMapping("/check")
    public AlertCheckSummaryResponse checkAlertsNow() {
        return alertService.checkPriceAlerts();
    }
}
