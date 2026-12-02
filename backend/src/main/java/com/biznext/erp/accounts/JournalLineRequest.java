package com.biznext.erp.accounts;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record JournalLineRequest(
        @NotNull(message = "accountId is required.") @Positive(message = "accountId must be positive.") Long accountId,
        @NotNull(message = "debit is required.") @PositiveOrZero(message = "debit must not be negative.") Double debit,
        @NotNull(message = "credit is required.") @PositiveOrZero(message = "credit must not be negative.") Double credit,
        @Size(max = 500, message = "Line description must not exceed 500 characters.") String description
) {}
