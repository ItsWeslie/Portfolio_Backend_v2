package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.experience.ExperienceRequest;
import com.weslie.portfolio.dto.experience.ExperienceResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Experience;
import com.weslie.portfolio.repository.ExperienceRepo;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExperienceService {

    private final ExperienceRepo repo;

    public PageResponse<ExperienceResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public ExperienceResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public ExperienceResponse create(ExperienceRequest request) {
        var item = new Experience();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public ExperienceResponse update(Long id, ExperienceRequest request) {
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

    private Experience find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void apply(Experience item, ExperienceRequest request) {
        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "End date must not precede start date");
        }
        if (request.currentJob() && request.endDate() != null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Current jobs cannot have an end date");
        }
        item.setCompany(request.company().strip());
        item.setDesignation(request.designation().strip());
        item.setStartDate(request.startDate());
        item.setEndDate(request.endDate());
        item.setDescription(request.description());
        item.setCurrentJob(request.currentJob());
    }

    private ExperienceResponse response(Experience item) {
        return new ExperienceResponse(item.getId(),
                item.getCompany(),
                item.getDesignation(),
                item.getStartDate(),
                item.getEndDate(),
                item.getDescription(),
                item.isCurrentJob(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
