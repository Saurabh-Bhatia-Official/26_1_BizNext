package com.biznext.erp.returns;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PurchaseReturnRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @NotNull(message = "purchaseInvoiceId is required.") @Positive(message = "purchaseInvoiceId must be positive.") Long purchaseInvoiceId,
        @NotNull(message = "supplierId is required.") @Positive(message = "supplierId must be positive.") Long supplierId,
        @Size(max = 1000, message = "reason must not exceed 1000 characters.") String reason,
        @Positive(message = "referenceAccountId must be positive.") Long referenceAccountId,
        @Size(max = 128, message = "createdBy must not exceed 128 characters.") String createdBy,
        @NotEmpty(message = "At least one return item is required.") @Valid List<ReturnItemRequest> items
) {}
