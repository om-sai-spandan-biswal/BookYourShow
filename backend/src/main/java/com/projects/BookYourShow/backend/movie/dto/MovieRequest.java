package com.projects.BookYourShow.backend.movie.dto;

import jakarta.validation.constraints.*;
import com.projects.BookYourShow.backend.movie.enums.Genre;
import com.projects.BookYourShow.backend.movie.enums.Language;
import java.util.Set;

public record MovieRequest(
        @NotBlank @Size(max = 255) String title,
        @NotEmpty Set<@NotNull Genre> genres,
        @NotNull @Positive Double duration,
        @NotNull Language language
) {}
