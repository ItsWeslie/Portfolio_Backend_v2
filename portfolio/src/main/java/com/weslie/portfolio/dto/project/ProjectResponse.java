package com.weslie.portfolio.dto.project;

import java.time.Instant;
import java.util.List;

public record ProjectResponse(
        Long id,
        String title,
        String slug,
        String description,
        String githubUrl,
        String liveUrl,
        Long imageId,
        int displayOrder,
        List<Long> technologyIds,
        String status,
        Instant createdAt,
        Instant updatedAt
) {}
