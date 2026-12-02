package com.biznext.erp.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Username is required.")
        @Size(min = 3, max = 128, message = "Username must be between 3 and 128 characters.")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "Username may contain only letters, digits, dots, underscores, and hyphens.")
        String username,

        @NotBlank(message = "Password is required.")
        @Size(min = 6, max = 128, message = "Password must be between 6 and 128 characters.")
        String password,

        @NotBlank(message = "Full name is required.")
        @Size(max = 255, message = "Full name must not exceed 255 characters.")
        String fullName,

        @Email(message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email must not exceed 255 characters.")
        String email,

        @Pattern(regexp = "^$|^[0-9+\\-() ]{7,20}$", message = "Please enter a valid phone number.")
        String phone,

        @Size(max = 32, message = "Role must not exceed 32 characters.")
        String role,

        @Positive(message = "businessId must be positive.")
        Long businessId
) {}
