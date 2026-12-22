package com.weslie.portfolio.dto.portfolio;

import java.util.List;

public record PublicProfileResponse(
        String fullName,
        String designation,
        String bio,
        String location,
        Long imageId,
        List<SocialLink> socialLinks
) {
    public record SocialLink(String platform, String url, int displayOrder) {}
}
