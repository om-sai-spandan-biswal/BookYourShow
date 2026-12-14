package com.projects.BookYourShow.backend.theater.dto;

import jakarta.validation.constraints.*;

public record TheaterRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 255) String city,
        @NotBlank @Size(max = 255) String address
) {}
