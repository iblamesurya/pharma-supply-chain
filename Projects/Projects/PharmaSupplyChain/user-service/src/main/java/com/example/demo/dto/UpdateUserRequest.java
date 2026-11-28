package com.example.demo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record UpdateUserRequest(
        @NotBlank(message = "Name is required")
        String name,

        @Email(message = "Valid email is required")
        @NotBlank(message = "Email is required")
        String email,

        String password,

        String role
) {
}
