package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AlertResponse(
        @JsonProperty("alert_id") long alertId,
        @JsonProperty("client_id") String clientId,
        @JsonProperty("customer_email") String customerEmail,
        @JsonProperty("route_code") String routeCode,
        @JsonProperty("origin_code") String originCode,
        @JsonProperty("destination_code") String destinationCode,
        @JsonProperty("travel_date") String travelDate,
        @JsonProperty("alert_type") String alertType,
        @JsonProperty("target_fare_inr") Integer targetFareInr,
        @JsonProperty("percent_drop") Double percentDrop,
        @JsonProperty("baseline_fare_inr") Integer baselineFareInr,
        @JsonProperty("is_active") boolean isActive,
        @JsonProperty("last_checked_at") String lastCheckedAt,
        @JsonProperty("last_observed_fare_inr") Integer lastObservedFareInr,
        @JsonProperty("last_triggered_fare_inr") Integer lastTriggeredFareInr,
        @JsonProperty("last_notified_at") String lastNotifiedAt,
        @JsonProperty("notification_status") String notificationStatus,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("recent_notifications") List<AlertNotificationDto> recentNotifications
) {
    public record AlertNotificationDto(
            @JsonProperty("notification_id") long notificationId,
            @JsonProperty("observed_fare_inr") int observedFareInr,
            @JsonProperty("trigger_reason") String triggerReason,
            @JsonProperty("status") String status,
            @JsonProperty("error_message") String errorMessage,
            @JsonProperty("sent_at") String sentAt
    ) {
    }

    public record AlertCheckSummaryResponse(
            @JsonProperty("checked_at") String checkedAt,
            @JsonProperty("alerts_checked") int alertsChecked,
            @JsonProperty("triggered") int triggered,
            @JsonProperty("notifications_sent") int notificationsSent,
            @JsonProperty("notifications_failed") int notificationsFailed,
            @JsonProperty("duplicates_skipped") int duplicatesSkipped,
            @JsonProperty("details") List<AlertCheckDetailDto> details
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AlertCheckDetailDto(
            @JsonProperty("alert_id") long alertId,
            @JsonProperty("route_code") String routeCode,
            @JsonProperty("status") String status,
            @JsonProperty("fare_inr") int fareInr,
            @JsonProperty("error") String error
    ) {
    }
}
