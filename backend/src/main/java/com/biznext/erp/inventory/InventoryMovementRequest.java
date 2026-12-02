package com.biznext.erp.inventory;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record InventoryMovementRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @NotNull(message = "productId is required.") @Positive(message = "productId must be positive.") Long productId,
        @NotNull(message = "warehouseId is required.") @Positive(message = "warehouseId must be positive.") Long warehouseId,
        @NotNull(message = "movementType is required.") InventoryMovementType movementType,
        @NotNull(message = "quantity is required.") @Positive(message = "quantity must be greater than zero.") Double quantity,
        @PositiveOrZero(message = "unitCost must not be negative.") Double unitCost,
        @Size(max = 64, message = "referenceType must not exceed 64 characters.") String referenceType,
        @Positive(message = "referenceId must be positive.") Long referenceId,
        @Size(max = 128, message = "createdBy must not exceed 128 characters.") String createdBy,
        @Size(max = 1000, message = "note must not exceed 1000 characters.") String note
) {}
