package com.biznext.erp.business;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record BusinessRequest(
        @NotBlank(message = "Business name is required.")
        @Size(max = 255, message = "Business name must not exceed 255 characters.")
        String name,

        @Size(max = 128, message = "Business type must not exceed 128 characters.")
        String type,

        @Size(max = 1000, message = "Address must not exceed 1000 characters.")
        String address,

        @Pattern(regexp = "^$|^[0-9+\\-() ]{7,20}$", message = "Please enter a valid phone number.")
        String phone,

        @Email(message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email must not exceed 255 characters.")
        String email,

        @Size(max = 255, message = "GST number must not exceed 255 characters.")
        String gstNumber,

        @Size(max = 16, message = "Currency code must not exceed 16 characters.")
        String currency,

        @Size(max = 8, message = "Currency symbol must not exceed 8 characters.")
        String currencySymbol,

        @Positive(message = "ownerId must be positive.")
        Long ownerId
) {}
