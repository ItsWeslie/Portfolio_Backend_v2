package com.weslie.portfolio.dto.certification;

import java.time.Instant;
import java.time.LocalDate;

public record CertificationResponse(
        Long id,
        String name,
        String issuer,
        LocalDate issuedDate,
        LocalDate expiryDate,
        String credentialId,
        String credentialUrl,
        Long documentId,
        Instant createdAt,
        Instant updatedAt
) {}
