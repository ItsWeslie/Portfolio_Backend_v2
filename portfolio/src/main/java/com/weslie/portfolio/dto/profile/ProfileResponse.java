package com.weslie.portfolio.dto.profile;

import java.time.Instant;

public record ProfileResponse(
        Long id,
        String fullName,
        String designation,
        String bio,
        String email,
        String location,
        Long imageId,
        Instant createdAt,
        Instant updatedAt
) {}
