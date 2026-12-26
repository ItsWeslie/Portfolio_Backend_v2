package com.weslie.portfolio.dto.education;

import java.time.Instant;
import java.time.LocalDate;

public record EducationResponse(
        Long id,
        String institution,
        String degree,
        String specialization,
        LocalDate startDate,
        LocalDate endDate,
        String description,
        Instant createdAt,
        Instant updatedAt
) {}
