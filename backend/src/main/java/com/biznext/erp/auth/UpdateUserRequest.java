package com.biznext.erp.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank(message = "Full name is required.")
        @Size(max = 255, message = "Full name must not exceed 255 characters.")
        String fullName,

        @NotBlank(message = "Please enter a valid email address.")
        @Email(message = "Please enter a valid email address.")
        @Pattern(regexp = "^\\s*[^@\\s]+@(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,}\\s*$", message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email must not exceed 255 characters.")
        String email,

        @Pattern(regexp = "^$|^[0-9+\\-() ]{7,20}$", message = "Please enter a valid phone number.")
        String phone,

        @Size(max = 32, message = "Role must not exceed 32 characters.")
        String role,

        Boolean active
) {}
