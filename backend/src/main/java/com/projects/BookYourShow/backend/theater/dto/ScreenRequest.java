package com.projects.BookYourShow.backend.theater.dto;

import jakarta.validation.constraints.*;

public record ScreenRequest(
        @NotBlank @Size(max = 255) String name
) {}
