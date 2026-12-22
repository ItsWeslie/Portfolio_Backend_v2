package com.weslie.portfolio.dto.portfolio;

import java.util.List;

public record PublicProjectResponse(
        Long id,
        String title,
        String slug,
        String description,
        String githubUrl,
        String liveUrl,
        Long imageId,
        int displayOrder,
        List<PublicTechnologyResponse> technologies
) {}
