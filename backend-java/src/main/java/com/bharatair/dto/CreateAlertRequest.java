package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateAlertRequest(
        @NotBlank(message = "client_id is required")
        @Size(min = 8, max = 64, message = "client_id must be between 8 and 64 characters")
        @JsonProperty("client_id")
        String clientId,

        @NotBlank(message = "customer_email is required")
        @Size(min = 5, max = 255, message = "customer_email must be between 5 and 255 characters")
        @JsonProperty("customer_email")
        String customerEmail,

        @NotBlank(message = "origin_code is required")
        @Size(min = 3, max = 3, message = "origin_code must be a 3-letter IATA code")
        @JsonProperty("origin_code")
        String originCode,

        @NotBlank(message = "destination_code is required")
        @Size(min = 3, max = 3, message = "destination_code must be a 3-letter IATA code")
        @JsonProperty("destination_code")
        String destinationCode,

        @NotNull(message = "travel_date is required")
        @JsonProperty("travel_date")
        LocalDate travelDate,

        @NotBlank(message = "alert_type is required")
        @JsonProperty("alert_type")
        String alertType,

        @Positive(message = "target_fare_inr must be greater than 0")
        @JsonProperty("target_fare_inr")
        Integer targetFareInr,

        @DecimalMin(value = "0.01", message = "percent_drop must be greater than 0")
        @DecimalMax(value = "95.0", message = "percent_drop must be <= 95")
        @JsonProperty("percent_drop")
        Double percentDrop
) {
}
