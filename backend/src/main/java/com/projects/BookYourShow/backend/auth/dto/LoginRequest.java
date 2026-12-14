package com.projects.BookYourShow.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @Email(message = "please provide a valid email")
        @NotBlank(message = "Email must not be blank")
        @Size(max = 255)
        String email,
        @NotBlank(message = "Password should not be blank")
        String rawPassword
) {
}
