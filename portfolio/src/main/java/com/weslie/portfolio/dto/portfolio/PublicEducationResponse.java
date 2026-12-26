package com.weslie.portfolio.dto.portfolio;

import java.time.LocalDate;

public record PublicEducationResponse(
        Long id,
        String institution,
        String degree,
        String specialization,
        LocalDate startDate,
        LocalDate endDate,
        String description
) {}
