package com.weslie.portfolio.dto.portfolio;

import java.time.LocalDate;

public record PublicCertificationResponse(
        Long id,
        String name,
        String issuer,
        LocalDate issuedDate,
        LocalDate expiryDate,
        String credentialUrl,
        Long documentId
) {}
