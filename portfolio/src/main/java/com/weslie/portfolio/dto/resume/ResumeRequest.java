package com.weslie.portfolio.dto.resume;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ResumeRequest(
        @NotBlank
        @Size(max = 150)
        String title,
        @NotNull
        @Positive
        Long documentId
) {}
