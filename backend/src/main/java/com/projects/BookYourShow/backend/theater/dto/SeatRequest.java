package com.projects.BookYourShow.backend.theater.dto;

import jakarta.validation.constraints.*;
import com.projects.BookYourShow.backend.theater.enums.SeatType;

public record SeatRequest(
        @NotBlank @Size(max = 255) String rowName,
        @NotNull @Positive Integer seatNumber,
        @NotNull SeatType type
) {}
