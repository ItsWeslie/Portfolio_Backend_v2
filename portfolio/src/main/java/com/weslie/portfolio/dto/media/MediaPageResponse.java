package com.weslie.portfolio.dto.media;

import java.util.List;

public record MediaPageResponse(
        List<MediaResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {}
