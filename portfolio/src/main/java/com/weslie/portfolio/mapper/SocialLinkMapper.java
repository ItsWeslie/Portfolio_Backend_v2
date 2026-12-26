package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.profile.SocialLinkRequest;
import com.weslie.portfolio.dto.profile.SocialLinkResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.SocialLink;
import com.weslie.portfolio.repository.ProfileRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SocialLinkMapper {

    private final ProfileRepo profiles;

    public void apply(SocialLink item, SocialLinkRequest request) {
        item.setProfile(profiles.findById(request.profileId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found")));
        item.setPlatform(request.platform().strip());
        item.setUrl(request.url());
        item.setDisplayOrder(request.displayOrder());
    }

    public SocialLinkResponse response(SocialLink item) {
        return new SocialLinkResponse(item.getId(),
                item.getProfile().getId(),
                item.getPlatform(),
                item.getUrl(),
                item.getDisplayOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

}
