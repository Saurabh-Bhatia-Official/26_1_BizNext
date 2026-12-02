package com.biznext.erp.audit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AuditLogRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @Size(max = 255, message = "userName must not exceed 255 characters.") String userName,
        @NotBlank(message = "moduleName is required.") @Size(max = 128, message = "moduleName must not exceed 128 characters.") String moduleName,
        @NotBlank(message = "entityType is required.") @Size(max = 128, message = "entityType must not exceed 128 characters.") String entityType,
        @Positive(message = "entityId must be positive.") Long entityId,
        @NotBlank(message = "action is required.") @Size(max = 64, message = "action must not exceed 64 characters.") String action,
        String previousValue,
        String newValue
) {}
