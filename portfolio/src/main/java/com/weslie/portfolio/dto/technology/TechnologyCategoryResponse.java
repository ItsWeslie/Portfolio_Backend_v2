package com.weslie.portfolio.dto.technology;

import java.time.Instant;

public record TechnologyCategoryResponse(
        Long id,
        String name,
        int displayOrder,
        Instant createdAt,
        Instant updatedAt
) {}
