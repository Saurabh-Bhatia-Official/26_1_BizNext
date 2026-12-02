package com.biznext.erp.accounts;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record JournalEntryRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @NotBlank(message = "Description is required.") @Size(max = 1000, message = "Description must not exceed 1000 characters.") String description,
        @Size(max = 64, message = "referenceType must not exceed 64 characters.") String referenceType,
        @Positive(message = "referenceId must be positive.") Long referenceId,
        @Size(max = 128, message = "createdBy must not exceed 128 characters.") String createdBy,
        @NotEmpty(message = "At least one journal line is required.") @Valid List<JournalLineRequest> lines
) {}
