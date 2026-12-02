package com.biznext.erp.discounts;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ProductDiscountRequest(
        @NotNull(message = "businessId is required.")
        @Positive(message = "businessId must be positive.")
        Long businessId,

        @NotNull(message = "productId is required.")
        @Positive(message = "productId must be positive.")
        Long productId,

        @DecimalMin(value = "0.0", message = "discountPercentage must not be negative.")
        @DecimalMax(value = "100.0", message = "discountPercentage must not exceed 100.")
        Double discountPercentage,

        @DecimalMin(value = "0.0", message = "discountAmount must not be negative.")
        Double discountAmount,

        Boolean active
) {}
