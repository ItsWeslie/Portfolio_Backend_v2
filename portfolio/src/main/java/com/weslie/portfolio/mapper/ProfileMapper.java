package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.profile.ProfileRequest;
import com.weslie.portfolio.dto.profile.ProfileResponse;
import com.weslie.portfolio.model.Profile;
import com.weslie.portfolio.validation.MediaValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProfileMapper {

    private final MediaValidator media;

    public void apply(Profile item, ProfileRequest request) {
        item.setFullName(request.fullName().strip());
        item.setDesignation(request.designation());
        item.setBio(request.bio());
        item.setEmail(request.email());
        item.setLocation(request.location());
        item.setImage(media.image(request.imageId()));
    }

    public ProfileResponse response(Profile item) {
        return new ProfileResponse(item.getId(),
                item.getFullName(),
                item.getDesignation(),
                item.getBio(),
                item.getEmail(),
                item.getLocation(),
                item.getImage() == null ? null : item.getImage().getId(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
