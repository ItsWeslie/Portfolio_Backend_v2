package com.weslie.portfolio.dto.media;

import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.enums.MediaVisibility;

import java.time.Instant;

public record MediaResponse(
        Long id,
        String fileName,
        String contentType,
        long fileSize,
        MediaStatus status,
        MediaVisibility visibility,
        Instant createdAt,
        Instant updatedAt
) {}
