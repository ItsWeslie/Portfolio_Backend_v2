package com.weslie.portfolio.dto.technology;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TechnologyCategoryRequest(
        @NotBlank
        @Size(max = 150)
        String name,
        @Min(0)
        Integer displayOrder
) {

    public TechnologyCategoryRequest {
        displayOrder = displayOrder == null ? 0 : displayOrder;
    }
}
