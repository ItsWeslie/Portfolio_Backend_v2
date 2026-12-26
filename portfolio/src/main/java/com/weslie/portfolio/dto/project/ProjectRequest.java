package com.weslie.portfolio.dto.project;

import com.weslie.portfolio.validation.ValidUrl;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record ProjectRequest(
        @NotBlank
        @Size(max = 150)
        String title,
        @NotBlank
        @Size(max = 150)
        @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*", message = "Use lowercase letters, numbers and hyphens")
        String slug,
        @Size(max = 20000)
        String description,
        @ValidUrl
        @Size(max = 2048)
        String githubUrl,
        @ValidUrl
        @Size(max = 2048)
        String liveUrl,
        @Positive
        Long imageId,
        @Min(0)
        Integer displayOrder,
        @Size(max = 100)
        Set<@NotNull @Positive Long> technologyIds
) {

    public ProjectRequest {
        displayOrder = displayOrder == null ? 0 : displayOrder;
    }
}
