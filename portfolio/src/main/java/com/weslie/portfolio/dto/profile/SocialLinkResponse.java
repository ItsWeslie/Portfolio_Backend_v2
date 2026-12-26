package com.weslie.portfolio.dto.profile;

import java.time.Instant;

public record SocialLinkResponse(
        Long id,
        Long profileId,
        String platform,
        String url,
        int displayOrder,
        Instant createdAt,
        Instant updatedAt
) {}
