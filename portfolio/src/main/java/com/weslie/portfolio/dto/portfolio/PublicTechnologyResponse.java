package com.weslie.portfolio.dto.portfolio;

public record PublicTechnologyResponse(
        Long id,
        String name,
        String iconKey,
        int displayOrder
) {}
