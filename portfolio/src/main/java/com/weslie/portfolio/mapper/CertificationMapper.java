package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.certification.CertificationRequest;
import com.weslie.portfolio.dto.certification.CertificationResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Certification;
import com.weslie.portfolio.validation.MediaValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CertificationMapper {

    private final MediaValidator media;

    public CertificationResponse response(Certification item) {
        return new CertificationResponse(item.getId(),
                item.getName(),
                item.getIssuer(),
                item.getIssuedDate(),
                item.getExpiryDate(),
                item.getCredentialId(),
                item.getCredentialUrl(),
                item.getDocument() == null ? null : item.getDocument().getId(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

    public void apply(Certification item, CertificationRequest request) {

        if (request.issuedDate() != null && request.expiryDate() != null
                && request.expiryDate().isBefore(request.issuedDate())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "End date must not precede start date");
        }

        item.setName(request.name().strip());
        item.setIssuer(request.issuer().strip());
        item.setIssuedDate(request.issuedDate());
        item.setExpiryDate(request.expiryDate());
        item.setCredentialId(request.credentialId());
        item.setCredentialUrl(request.credentialUrl());
        item.setDocument(media.certificate(request.documentId()));
    }

}
