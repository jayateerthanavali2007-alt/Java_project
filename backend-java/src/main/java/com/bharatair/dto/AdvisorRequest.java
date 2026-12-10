package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record AdvisorRequest(
        @NotBlank(message = "question is required")
        @Size(min = 2, max = 500, message = "question must be between 2 and 500 characters")
        @JsonProperty("question")
        String question,

        @Size(min = 3, max = 3, message = "origin must be a 3-letter IATA code")
        @JsonProperty("origin")
        String origin,

        @Size(min = 3, max = 3, message = "destination must be a 3-letter IATA code")
        @JsonProperty("destination")
        String destination,

        @JsonProperty("travel_date")
        LocalDate travelDate,

        @JsonProperty("start_date")
        LocalDate startDate,

        @JsonProperty("end_date")
        LocalDate endDate,

        @Positive(message = "budget_inr must be greater than 0")
        @JsonProperty("budget_inr")
        Integer budgetInr,

        @Positive(message = "current_fare must be greater than 0")
        @JsonProperty("current_fare")
        Integer currentFare
) {
    public String resolvedOrigin() {
        return origin == null || origin.isBlank() ? "BLR" : origin.trim();
    }

    public String resolvedDestination() {
        return destination == null || destination.isBlank() ? "DEL" : destination.trim();
    }
}
