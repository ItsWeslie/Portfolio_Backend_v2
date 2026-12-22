package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.education.EducationRequest;
import com.weslie.portfolio.dto.education.EducationResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Education;
import com.weslie.portfolio.repository.EducationRepo;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EducationService {

    private final EducationRepo repo;

    public PageResponse<EducationResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public EducationResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public EducationResponse create(EducationRequest request) {
        var item = new Education();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public EducationResponse update(Long id, EducationRequest request) {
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

    private Education find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void apply(Education item, EducationRequest request) {
        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "End date must not precede start date");
        }
        item.setInstitution(request.institution().strip());
        item.setDegree(request.degree().strip());
        item.setSpecialization(request.specialization());
        item.setStartDate(request.startDate());
        item.setEndDate(request.endDate());
        item.setDescription(request.description());
    }

    private EducationResponse response(Education item) {
        return new EducationResponse(item.getId(),
                item.getInstitution(),
                item.getDegree(),
                item.getSpecialization(),
                item.getStartDate(),
                item.getEndDate(),
                item.getDescription(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
