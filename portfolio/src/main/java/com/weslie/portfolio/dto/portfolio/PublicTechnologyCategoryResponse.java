package com.weslie.portfolio.dto.portfolio;

import java.util.List;

public record PublicTechnologyCategoryResponse(
        Long id,
        String name,
        int displayOrder,
        List<PublicTechnologyResponse> technologies
) {}
