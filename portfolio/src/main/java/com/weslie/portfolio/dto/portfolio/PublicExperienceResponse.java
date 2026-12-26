package com.weslie.portfolio.dto.portfolio;

import java.time.LocalDate;

public record PublicExperienceResponse(
        Long id,
        String company,
        String designation,
        LocalDate startDate,
        LocalDate endDate,
        String description,
        boolean currentJob
) {}
