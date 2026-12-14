package com.projects.BookYourShow.backend.booking.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record BookingRequest(
        @NotEmpty List<@NotNull @Positive Long> showSeatIds
) {
    @AssertTrue(message = "Duplicate show seat IDs are not allowed")
    public boolean isSeatSelectionUnique() {
        return showSeatIds == null || showSeatIds.stream().distinct().count() == showSeatIds.size();
    }
}
