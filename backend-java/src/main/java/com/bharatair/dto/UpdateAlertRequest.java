package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateAlertRequest(
        @NotBlank(message = "client_id is required")
        @Size(min = 8, max = 64, message = "client_id must be between 8 and 64 characters")
        @JsonProperty("client_id")
        String clientId,

        @NotNull(message = "is_active is required")
        @JsonProperty("is_active")
        Boolean isActive
) {
}
