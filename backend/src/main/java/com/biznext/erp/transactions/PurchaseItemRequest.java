package com.biznext.erp.transactions;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PurchaseItemRequest(
        @NotNull(message = "productId is required.")
        @Positive(message = "productId must be positive.")
        Long productId,

        @NotNull(message = "quantity is required.")
        @Positive(message = "quantity must be greater than zero.")
        Double quantity,

        @NotNull(message = "purchasePrice is required.")
        @DecimalMin(value = "0.0", message = "purchasePrice must not be negative.")
        Double purchasePrice,

        @DecimalMin(value = "0.0", message = "discount must not be negative.")
        Double discount,

        @DecimalMin(value = "0.0", message = "taxAmount must not be negative.")
        Double taxAmount,

        @NotNull(message = "total is required.")
        @DecimalMin(value = "0.0", message = "total must not be negative.")
        Double total
) {}
