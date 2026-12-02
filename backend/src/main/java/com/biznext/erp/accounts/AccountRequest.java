package com.biznext.erp.accounts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AccountRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @NotBlank(message = "Account code is required.") @Size(max = 64, message = "Account code must not exceed 64 characters.") String code,
        @NotBlank(message = "Account name is required.") @Size(max = 255, message = "Account name must not exceed 255 characters.") String name,
        @NotBlank(message = "Account type is required.") @Size(max = 64, message = "Account type must not exceed 64 characters.") String type
) {}
