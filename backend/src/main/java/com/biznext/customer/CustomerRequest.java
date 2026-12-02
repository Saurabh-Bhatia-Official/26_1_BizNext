package com.biznext.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotNull(message = "businessId is required") @Positive(message = "businessId must be positive") Long businessId,
        @NotBlank(message = "Customer name is required") @Size(max = 255, message = "Customer name must not exceed 255 characters") String name,
        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^[0-9+\\-() ]{10,15}$", message = "Please enter a valid mobile number")
        String phone,
        @Email(message = "Please enter a valid email address") @Size(max = 255, message = "Email must not exceed 255 characters") String email,
        @Size(max = 1000, message = "Address must not exceed 1000 characters") String address,
        @Size(max = 255, message = "GST number must not exceed 255 characters") String gstNumber,
        @Positive(message = "customerTypeId must be positive") Long customerTypeId,
        @PositiveOrZero(message = "balance must not be negative") Double balance,
        @PositiveOrZero(message = "loyaltyPoints must not be negative") Double loyaltyPoints
) {
}
