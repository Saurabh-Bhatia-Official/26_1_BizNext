package com.biznext.erp.transactions;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PurchaseRequest(
        @NotNull(message = "businessId is required.")
        @Positive(message = "businessId must be positive.")
        Long businessId,

        @NotNull(message = "supplierId is required.")
        @Positive(message = "supplierId must be positive.")
        Long supplierId,

        @NotBlank(message = "Invoice number is required.")
        @Size(max = 255, message = "Invoice number must not exceed 255 characters.")
        String invoiceNo,

        @NotNull(message = "subtotal is required.")
        @DecimalMin(value = "0.0", message = "subtotal must not be negative.")
        Double subtotal,

        @DecimalMin(value = "0.0", message = "discount must not be negative.")
        Double discount,

        @DecimalMin(value = "0.0", message = "taxAmount must not be negative.")
        Double taxAmount,

        @NotNull(message = "grandTotal is required.")
        @DecimalMin(value = "0.0", message = "grandTotal must not be negative.")
        Double grandTotal,

        @DecimalMin(value = "0.0", message = "paidAmount must not be negative.")
        Double paidAmount,

        @DecimalMin(value = "0.0", message = "balanceDue must not be negative.")
        Double balanceDue,

        @Size(max = 32, message = "paymentStatus must not exceed 32 characters.")
        String paymentStatus,

        @Size(max = 32, message = "status must not exceed 32 characters.")
        String status,

        @Positive(message = "accountId must be positive.")
        Long accountId,

        @Size(max = 2000, message = "documentUrl must not exceed 2000 characters.")
        String documentUrl,

        @Size(max = 255, message = "documentPublicId must not exceed 255 characters.")
        String documentPublicId,

        @NotEmpty(message = "At least one purchase item is required.")
        @Valid
        List<PurchaseItemRequest> items
) {}
