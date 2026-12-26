package com.weslie.portfolio.dto.profile;

import com.weslie.portfolio.validation.ValidUrl;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SocialLinkRequest(
        @NotNull
        @Positive
        Long profileId,
        @NotBlank
        @Size(max = 80)
        String platform,
        @NotBlank
        @ValidUrl
        @Size(max = 2048)
        String url,
        @Min(0)
        Integer displayOrder
) {

    public SocialLinkRequest {
        displayOrder = displayOrder == null ? 0 : displayOrder;
    }
}
