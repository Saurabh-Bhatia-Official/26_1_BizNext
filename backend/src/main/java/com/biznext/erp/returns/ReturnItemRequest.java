package com.biznext.erp.returns;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReturnItemRequest(
        @NotNull(message = "productId is required.") @Positive(message = "productId must be positive.") Long productId,
        @NotNull(message = "quantity is required.") @Positive(message = "quantity must be greater than zero.") Double quantity,
        @NotNull(message = "unitPrice is required.") @Positive(message = "unitPrice must be greater than zero.") Double unitPrice,
        @Size(max = 1000, message = "reason must not exceed 1000 characters.") String reason,
        @Positive(message = "originalQuantity must be greater than zero.") Double originalQuantity
) {}
