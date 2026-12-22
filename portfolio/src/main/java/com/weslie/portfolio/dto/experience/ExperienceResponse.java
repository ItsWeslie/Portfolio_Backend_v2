package com.weslie.portfolio.dto.experience;

import java.time.Instant;
import java.time.LocalDate;

public record ExperienceResponse(
        Long id,
        String company,
        String designation,
        LocalDate startDate,
        LocalDate endDate,
        String description,
        boolean currentJob,
        Instant createdAt,
        Instant updatedAt
) {}
