package com.biznext.erp.suppliers;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @NotBlank(message = "Supplier name is required.") @Size(max = 255, message = "Supplier name must not exceed 255 characters.") String name,
        @Pattern(regexp = "^$|^[0-9+\\-() ]{7,20}$", message = "Please enter a valid phone number.") String phone,
        @Email(message = "Please enter a valid email address.") @Size(max = 255, message = "Email must not exceed 255 characters.") String email,
        @Size(max = 1000, message = "Address must not exceed 1000 characters.") String address,
        @Size(max = 255, message = "GST number must not exceed 255 characters.") String gstNumber,
        @PositiveOrZero(message = "Supplier balance must not be negative.") Double balance,
        Boolean active
) {}
