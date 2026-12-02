package com.biznext.erp.transactions;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SaleItemRequest(
        @NotNull(message = "productId is required.")
        @Positive(message = "productId must be positive.")
        Long productId,

        @NotNull(message = "quantity is required.")
        @Positive(message = "quantity must be greater than zero.")
        Double quantity,

        @NotNull(message = "price is required.")
        @DecimalMin(value = "0.0", message = "price must not be negative.")
        Double price,

        @DecimalMin(value = "0.0", message = "purchasePrice must not be negative.")
        Double purchasePrice,

        @DecimalMin(value = "0.0", message = "discount must not be negative.")
        Double discount,

        @DecimalMin(value = "0.0", message = "gstAmount must not be negative.")
        Double gstAmount,

        @NotNull(message = "total is required.")
        @DecimalMin(value = "0.0", message = "total must not be negative.")
        Double total
) {}
