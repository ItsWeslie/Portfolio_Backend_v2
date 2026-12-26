package com.weslie.portfolio.dto.resume;

import java.time.Instant;

public record ResumeResponse(
        Long id,
        String title,
        Long documentId,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {}
