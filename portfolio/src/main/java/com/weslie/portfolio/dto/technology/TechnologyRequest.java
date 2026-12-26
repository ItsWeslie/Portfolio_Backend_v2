package com.weslie.portfolio.dto.technology;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record TechnologyRequest(
        @NotBlank
        @Size(max = 150)
        String name,
        @NotNull
        @Positive
        Long categoryId,
        @Size(max = 150)
        String iconKey,
        @Min(0)
        Integer displayOrder
) {

    public TechnologyRequest {
        displayOrder = displayOrder == null ? 0 : displayOrder;
    }
}
