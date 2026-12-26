package com.weslie.portfolio.dto.education;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record EducationRequest(
        @NotBlank
        @Size(max = 255)
        String institution,
        @NotBlank
        @Size(max = 255)
        String degree,
        @Size(max = 255)
        String specialization,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 20000)
        String description
) {}
