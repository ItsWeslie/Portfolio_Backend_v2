package com.weslie.portfolio.dto.technology;

import java.time.Instant;

public record TechnologyResponse(
        Long id,
        String name,
        Long categoryId,
        String iconKey,
        int displayOrder,
        Instant createdAt,
        Instant updatedAt
) {}
