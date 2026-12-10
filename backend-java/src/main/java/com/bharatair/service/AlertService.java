package com.bharatair.service;

import com.bharatair.config.DatabaseInitializer;
import com.bharatair.dto.AlertResponse;
import com.bharatair.dto.AlertResponse.AlertCheckDetailDto;
import com.bharatair.dto.AlertResponse.AlertCheckSummaryResponse;
import com.bharatair.dto.AlertResponse.AlertNotificationDto;
import com.bharatair.dto.CreateAlertRequest;
import com.bharatair.entity.AlertNotificationEntity;
import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.entity.RouteEntity;
import com.bharatair.exception.BadRequestException;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.repository.AlertRepository;
import com.bharatair.repository.AlertRepository.ActiveAlertFareRow;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.EmailNotificationService.EmailResult;
import com.bharatair.util.StatsMathUtil;
import com.bharatair.util.ValidationUtil;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business service for price drop alert CRUD, evaluation, deduplication, and notifications.
 */
@Service
public class AlertService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final AlertRepository alertRepository;
    private final RouteRepository routeRepository;
    private final DatabaseInitializer databaseInitializer;
    private final EmailNotificationService emailNotificationService;

    public AlertService(
            AlertRepository alertRepository,
            RouteRepository routeRepository,
            DatabaseInitializer databaseInitializer,
            EmailNotificationService emailNotificationService
    ) {
        this.alertRepository = alertRepository;
        this.routeRepository = routeRepository;
        this.databaseInitializer = databaseInitializer;
        this.emailNotificationService = emailNotificationService;
    }

    public AlertResponse createPriceAlert(CreateAlertRequest request) {
        databaseInitializer.ensureAlertTables();

        String cleanClient = request.clientId().trim();
        String cleanEmail = request.customerEmail().trim().toLowerCase(Locale.ROOT);
        String origin = request.originCode().trim().toUpperCase(Locale.ROOT);
        String destination = request.destinationCode().trim().toUpperCase(Locale.ROOT);
        String alertType = request.alertType().trim();

        if (cleanClient.length() < 8) {
            throw new BadRequestException("Invalid client_id.");
        }
        if (!ValidationUtil.isValidEmail(cleanEmail)) {
            throw new BadRequestException("Please enter a valid email address.");
        }
        if (!"target_fare".equals(alertType) && !"percent_drop".equals(alertType)) {
            throw new BadRequestException("alert_type must be 'target_fare' or 'percent_drop'.");
        }
        if ("target_fare".equals(alertType) && (request.targetFareInr() == null || request.targetFareInr() <= 0)) {
            throw new BadRequestException("target_fare_inr must be greater than 0.");
        }
        if ("percent_drop".equals(alertType)
                && (request.percentDrop() == null || request.percentDrop() <= 0 || request.percentDrop() > 95.0)) {
            throw new BadRequestException("percent_drop must be between 0 and 95.");
        }

        String routeCode = origin + "-" + destination;
        RouteEntity route = routeRepository.findByRouteCode(routeCode)
                .orElseThrow(() -> new BadRequestException("Route " + routeCode + " not found in database."));

        Integer baseline = alertRepository.lookupBaselineFare(route.routeId(), request.travelDate()).orElse(null);

        PriceAlertEntity created = alertRepository.insertAlert(
                cleanClient,
                cleanEmail,
                route.routeCode(),
                route.originCode(),
                route.destinationCode(),
                request.travelDate(),
                alertType,
                "target_fare".equals(alertType) ? request.targetFareInr() : null,
                "percent_drop".equals(alertType) ? StatsMathUtil.round2(request.percentDrop()) : null,
                baseline
        );
        return serializeAlert(created, null);
    }

    public List<AlertResponse> listPriceAlerts(String clientId, String customerEmail) {
        databaseInitializer.ensureAlertTables();
        List<PriceAlertEntity> alerts = alertRepository.findByClient(clientId, customerEmail);
        if (alerts.isEmpty()) {
            return List.of();
        }
        List<Long> ids = alerts.stream().map(PriceAlertEntity::alertId).toList();
        Map<Long, List<AlertNotificationEntity>> notificationsByAlert = alertRepository.findNotificationsByAlertIds(ids);

        List<AlertResponse> out = new ArrayList<>(alerts.size());
        for (PriceAlertEntity alert : alerts) {
            List<AlertNotificationEntity> rawNotifs = notificationsByAlert.getOrDefault(alert.alertId(), List.of());
            List<AlertNotificationDto> recent = rawNotifs.stream()
                    .limit(5)
                    .map(n -> new AlertNotificationDto(
                            n.notificationId(),
                            n.observedFareInr(),
                            n.triggerReason(),
                            n.status(),
                            n.errorMessage(),
                            n.sentAt() != null ? n.sentAt().toString() : null
                    ))
                    .toList();
            out.add(serializeAlert(alert, recent));
        }
        return out;
    }

    public AlertResponse updateAlertStatus(long alertId, String clientId, boolean isActive) {
        databaseInitializer.ensureAlertTables();
        PriceAlertEntity updated = alertRepository.updateStatus(alertId, clientId, isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Alert not found for this client"));
        return serializeAlert(updated, null);
    }

    public void deletePriceAlert(long alertId, String clientId) {
        databaseInitializer.ensureAlertTables();
        boolean deleted = alertRepository.deleteAlert(alertId, clientId);
        if (!deleted) {
            throw new ResourceNotFoundException("Alert not found for this client");
        }
    }

    @Transactional
    public AlertCheckSummaryResponse checkPriceAlerts() {
        databaseInitializer.ensureAlertTables();
        LocalDateTime nowDt = LocalDateTime.now(IST).withNano(0);
        List<ActiveAlertFareRow> rows = alertRepository.findActiveAlertsWithCurrentFares();

        int alertsChecked = 0;
        int triggered = 0;
        int notificationsSent = 0;
        int notificationsFailed = 0;
        int duplicatesSkipped = 0;
        List<AlertCheckDetailDto> details = new ArrayList<>();

        for (ActiveAlertFareRow row : rows) {
            alertsChecked++;
            PriceAlertEntity alert = row.alert();
            boolean hasData = (row.flightCount() != null && row.flightCount() > 0)
                    && ((row.minInr() != null && row.minInr() > 0) || (row.meanInr() != null && row.meanInr() > 0));

            if (!hasData) {
                alertRepository.markCheckedNoData(alert.alertId(), nowDt);
                continue;
            }

            double rawFare = (row.minInr() != null && row.minInr() > 0) ? row.minInr() : row.meanInr();
            int observedFare = (int) Math.round(rawFare);
            int baseline = alert.baselineFareInr() != null ? alert.baselineFareInr() : observedFare;

            boolean conditionMet = false;
            String reason = "";

            if ("target_fare".equals(alert.alertType()) && alert.targetFareInr() != null) {
                int target = alert.targetFareInr();
                if (observedFare <= target) {
                    conditionMet = true;
                    reason = String.format(
                            Locale.US,
                            "Observed fare ₹%s met target <= ₹%s",
                            StatsMathUtil.formatCommaInt(observedFare),
                            StatsMathUtil.formatCommaInt(target)
                    );
                }
            } else if ("percent_drop".equals(alert.alertType()) && alert.percentDrop() != null && baseline > 0) {
                double reqPct = alert.percentDrop();
                double actualPct = ((baseline - observedFare) / (double) baseline) * 100.0;
                if (actualPct >= reqPct) {
                    conditionMet = true;
                    reason = String.format(
                            Locale.US,
                            "Fare dropped %.1f%% from ₹%s to ₹%s (target >= %.1f%%)",
                            actualPct,
                            StatsMathUtil.formatCommaInt(baseline),
                            StatsMathUtil.formatCommaInt(observedFare),
                            reqPct
                    );
                }
            }

            if (!conditionMet) {
                alertRepository.markMonitoring(alert.alertId(), nowDt, observedFare, baseline);
                continue;
            }

            triggered++;

            Integer lastTrig = alert.lastTriggeredFareInr();
            if ("sent".equals(alert.notificationStatus()) && lastTrig != null && observedFare >= lastTrig) {
                duplicatesSkipped++;
                alertRepository.markDuplicateChecked(alert.alertId(), nowDt, observedFare);
                alertRepository.insertNotification(
                        alert.alertId(),
                        observedFare,
                        reason,
                        "skipped_duplicate",
                        "Already notified at ₹" + StatsMathUtil.formatCommaInt(lastTrig) + "; skipping duplicate.",
                        nowDt
                );
                details.add(new AlertCheckDetailDto(
                        alert.alertId(),
                        alert.routeCode(),
                        "skipped_duplicate",
                        observedFare,
                        null
                ));
                continue;
            }

            String subject = String.format(
                    Locale.US,
                    "BharatAir Price Alert: %s on %s at ₹%s",
                    alert.routeCode(),
                    alert.travelDate(),
                    StatsMathUtil.formatCommaInt(observedFare)
            );
            String body = String.format(
                    Locale.US,
                    "BharatAir Index Price Drop Notification\n\n"
                            + "Route: %s\n"
                            + "Travel Date: %s\n"
                            + "Observed Lowest Fare: ₹%s\n"
                            + "Reason: %s\n"
                            + "Checked At (IST): %s\n\n"
                            + "Note: Fares reflect the latest collected dataset in BharatAir Index and may change on airline booking sites.",
                    alert.routeCode(),
                    alert.travelDate(),
                    StatsMathUtil.formatCommaInt(observedFare),
                    reason,
                    nowDt
            );

            EmailResult emailResult = emailNotificationService.sendEmailNotification(alert.customerEmail(), subject, body);
            String notifStatus = emailResult.sent() ? "sent" : "failed";
            if (emailResult.sent()) {
                notificationsSent++;
            } else {
                notificationsFailed++;
            }

            alertRepository.markNotified(alert.alertId(), nowDt, observedFare, baseline, notifStatus);
            alertRepository.insertNotification(
                    alert.alertId(),
                    observedFare,
                    reason,
                    notifStatus,
                    emailResult.errorMessage(),
                    nowDt
            );
            details.add(new AlertCheckDetailDto(
                    alert.alertId(),
                    alert.routeCode(),
                    notifStatus,
                    observedFare,
                    emailResult.errorMessage()
            ));
        }

        return new AlertCheckSummaryResponse(
                nowDt.toString(),
                alertsChecked,
                triggered,
                notificationsSent,
                notificationsFailed,
                duplicatesSkipped,
                details
        );
    }

    private AlertResponse serializeAlert(PriceAlertEntity row, List<AlertNotificationDto> recentNotifications) {
        return new AlertResponse(
                row.alertId(),
                row.clientId(),
                row.customerEmail(),
                row.routeCode(),
                row.originCode(),
                row.destinationCode(),
                row.travelDate().toString(),
                row.alertType(),
                row.targetFareInr(),
                row.percentDrop(),
                row.baselineFareInr(),
                row.isActive(),
                row.lastCheckedAt() != null ? row.lastCheckedAt().toString() : null,
                row.lastObservedFareInr(),
                row.lastTriggeredFareInr(),
                row.lastNotifiedAt() != null ? row.lastNotifiedAt().toString() : null,
                row.notificationStatus(),
                row.createdAt() != null ? row.createdAt().toString() : null,
                recentNotifications
        );
    }
}
