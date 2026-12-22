package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.certification.CertificationRequest;
import com.weslie.portfolio.dto.certification.CertificationResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Certification;
import com.weslie.portfolio.repository.CertificationRepo;
import com.weslie.portfolio.validation.MediaValidator;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CertificationService {

    private final CertificationRepo repo;
    private final MediaValidator media;

    public PageResponse<CertificationResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public CertificationResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public CertificationResponse create(CertificationRequest request) {
        var item = new Certification();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public CertificationResponse update(Long id, CertificationRequest request) {
        var item = find(id);
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public void delete(Long id) {
        var item = find(id);
        repo.delete(item);
        repo.flush();
    }

    private Certification find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void apply(Certification item, CertificationRequest request) {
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

    private CertificationResponse response(Certification item) {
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
}
