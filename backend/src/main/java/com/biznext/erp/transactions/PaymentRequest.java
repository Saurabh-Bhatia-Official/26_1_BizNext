package com.biznext.erp.transactions;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaymentRequest(
        @Positive(message = "businessId must be positive.")
        Long businessId,

        @NotNull(message = "Payment amount is required.")
        @Positive(message = "Payment amount must be greater than zero.")
        Double amount,

        @Size(max = 64, message = "paymentMode must not exceed 64 characters.")
        String paymentMode,

        @Positive(message = "accountId must be positive.")
        Long accountId
) {}
