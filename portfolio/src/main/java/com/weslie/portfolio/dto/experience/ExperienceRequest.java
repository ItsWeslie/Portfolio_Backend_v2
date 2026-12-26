package com.weslie.portfolio.dto.experience;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ExperienceRequest(
        @NotBlank
        @Size(max = 255)
        String company,
        @NotBlank
        @Size(max = 150)
        String designation,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 20000)
        String description,
        Boolean currentJob
) {

    public ExperienceRequest {
        currentJob = Boolean.TRUE.equals(currentJob);
    }
}
