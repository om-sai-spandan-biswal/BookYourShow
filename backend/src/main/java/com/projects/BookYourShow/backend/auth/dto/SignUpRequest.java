package com.projects.BookYourShow.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignUpRequest(
        @NotBlank(message = "Name should Not be blank")
        @Size(max = 255)
        String name,
        @Email(message = "Email must be valid")
        @NotBlank(message = "Email must not be blank")
        @Size(max = 255)
        String email,
        @NotBlank(message = "Password should not be blank")
        @Size(min = 8, message = "Password must have at least 8 characters")
        String rawPassword
) {
}
