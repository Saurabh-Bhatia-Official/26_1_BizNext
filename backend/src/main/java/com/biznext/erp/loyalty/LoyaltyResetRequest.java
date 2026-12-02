package com.biznext.erp.loyalty;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record LoyaltyResetRequest(
        @NotNull(message = "businessId is required.")
        @Positive(message = "businessId must be positive.")
        Long businessId,

        @NotNull(message = "customerId is required.")
        @Positive(message = "customerId must be positive.")
        Long customerId,

        @Size(max = 500, message = "reason must not exceed 500 characters.")
        String reason,

        @Size(max = 128, message = "createdBy must not exceed 128 characters.")
        String createdBy
) {}
