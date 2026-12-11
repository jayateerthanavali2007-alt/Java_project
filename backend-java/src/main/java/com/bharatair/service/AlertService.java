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
import com.bharatair.model.AlertType;
import com.bharatair.model.NotificationStatus;
import com.bharatair.repository.AlertRepository;
import com.bharatair.repository.AlertRepository.ActiveAlertFareRow;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.EmailNotificationService.EmailResult;
import com.bharatair.service.alert.AlertEvaluationRule;
import com.bharatair.service.alert.AlertEvaluationRule.EvaluationOutcome;
import com.bharatair.util.StatsMathUtil;
import com.bharatair.util.ValidationUtil;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Business service for price drop alert CRUD, polymorphic rule evaluation, deduplication, and notifications.
 */
@Service
public class AlertService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final AlertRepository alertRepository;
    private final RouteRepository routeRepository;
    private final DatabaseInitializer databaseInitializer;
    private final EmailNotificationService emailNotificationService;
    private final Map<AlertType, AlertEvaluationRule> ruleRegistry;

    public AlertService(
            AlertRepository alertRepository,
            RouteRepository routeRepository,
            DatabaseInitializer databaseInitializer,
            EmailNotificationService emailNotificationService,
            List<AlertEvaluationRule> evaluationRules
    ) {
        this.alertRepository = alertRepository;
        this.routeRepository = routeRepository;
        this.databaseInitializer = databaseInitializer;
        this.emailNotificationService = emailNotificationService;
        this.ruleRegistry = new EnumMap<>(AlertType.class);
        for (AlertEvaluationRule rule : evaluationRules) {
            this.ruleRegistry.put(rule.supportedType(), rule);
        }
    }

    public AlertResponse createPriceAlert(CreateAlertRequest request) {
        databaseInitializer.ensureAlertTables();

        String cleanClient = request.clientId().trim();
        String cleanEmail = request.customerEmail().trim().toLowerCase(Locale.ROOT);
        String origin = request.originCode().trim().toUpperCase(Locale.ROOT);
        String destination = request.destinationCode().trim().toUpperCase(Locale.ROOT);
        AlertType alertType = AlertType.fromCode(request.alertType());

        if (cleanClient.length() < 8) {
            throw new BadRequestException("Invalid client_id.");
        }
        if (!ValidationUtil.isValidEmail(cleanEmail)) {
            throw new BadRequestException("Please enter a valid email address.");
        }
        if (alertType == AlertType.TARGET_FARE && (request.targetFareInr() == null || request.targetFareInr() <= 0)) {
            throw new BadRequestException("target_fare_inr must be greater than 0.");
        }
        if (alertType == AlertType.PERCENT_DROP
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
                alertType.code(),
                alertType == AlertType.TARGET_FARE ? request.targetFareInr() : null,
                alertType == AlertType.PERCENT_DROP ? StatsMathUtil.round2(request.percentDrop()) : null,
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

            AlertType type = AlertType.fromCode(alert.alertType());
            AlertEvaluationRule rule = ruleRegistry.get(type);
            EvaluationOutcome outcome = rule != null
                    ? rule.evaluate(alert, observedFare, baseline)
                    : EvaluationOutcome.notTriggered();

            if (!outcome.triggered()) {
                alertRepository.markMonitoring(alert.alertId(), nowDt, observedFare, baseline);
                continue;
            }

            String reason = outcome.reason();
            triggered++;

            Integer lastTrig = alert.lastTriggeredFareInr();
            if (NotificationStatus.SENT.code().equals(alert.notificationStatus())
                    && lastTrig != null && observedFare >= lastTrig) {
                duplicatesSkipped++;
                alertRepository.markDuplicateChecked(alert.alertId(), nowDt, observedFare);
                alertRepository.insertNotification(
                        alert.alertId(),
                        observedFare,
                        reason,
                        NotificationStatus.SKIPPED_DUPLICATE.code(),
                        "Already notified at ₹" + StatsMathUtil.formatCommaInt(lastTrig) + "; skipping duplicate.",
                        nowDt
                );
                details.add(new AlertCheckDetailDto(
                        alert.alertId(),
                        alert.routeCode(),
                        NotificationStatus.SKIPPED_DUPLICATE.code(),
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
            String notifStatus = emailResult.sent() ? NotificationStatus.SENT.code() : NotificationStatus.FAILED.code();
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
