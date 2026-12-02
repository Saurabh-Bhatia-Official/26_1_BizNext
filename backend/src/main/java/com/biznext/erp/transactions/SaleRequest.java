package com.biznext.erp.transactions;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SaleRequest(
        @NotNull(message = "businessId is required.")
        @Positive(message = "businessId must be positive.")
        Long businessId,

        @NotBlank(message = "Invoice number is required.")
        @Size(max = 255, message = "Invoice number must not exceed 255 characters.")
        String invoiceNo,

        @Positive(message = "customerId must be positive.")
        Long customerId,

        @NotNull(message = "subtotal is required.")
        @DecimalMin(value = "0.0", message = "subtotal must not be negative.")
        Double subtotal,

        @DecimalMin(value = "0.0", message = "discount must not be negative.")
        Double discount,

        @DecimalMin(value = "0.0", message = "gstAmount must not be negative.")
        Double gstAmount,

        @NotNull(message = "grandTotal is required.")
        @DecimalMin(value = "0.0", message = "grandTotal must not be negative.")
        Double grandTotal,

        @DecimalMin(value = "0.0", message = "paidAmount must not be negative.")
        Double paidAmount,

        @DecimalMin(value = "0.0", message = "balanceDue must not be negative.")
        Double balanceDue,

        @Size(max = 64, message = "paymentMode must not exceed 64 characters.")
        String paymentMode,

        @Positive(message = "accountId must be positive.")
        Long accountId,

        @Size(max = 2000, message = "notes must not exceed 2000 characters.")
        String notes,

        @Size(max = 64, message = "status must not exceed 64 characters.")
        String status,

        @PositiveOrZero(message = "pointsEarned must not be negative.")
        Double pointsEarned,

        @PositiveOrZero(message = "pointsRedeemed must not be negative.")
        Double pointsRedeemed,

        @DecimalMin(value = "0.0", message = "loyaltyDiscount must not be negative.")
        Double loyaltyDiscount,

        @NotEmpty(message = "At least one sale item is required.")
        @Valid
        List<SaleItemRequest> items
) {}
