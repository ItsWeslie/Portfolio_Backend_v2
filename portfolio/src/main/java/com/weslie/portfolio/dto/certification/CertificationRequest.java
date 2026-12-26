package com.weslie.portfolio.dto.certification;

import com.weslie.portfolio.validation.ValidUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CertificationRequest(
        @NotBlank
        @Size(max = 255)
        String name,
        @NotBlank
        @Size(max = 255)
        String issuer,
        LocalDate issuedDate,
        LocalDate expiryDate,
        @Size(max = 255)
        String credentialId,
        @ValidUrl
        @Size(max = 2048)
        String credentialUrl,
        @Positive
        Long documentId
) {}
