package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.education.EducationRequest;
import com.weslie.portfolio.dto.education.EducationResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.EducationMapper;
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
    private final EducationMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<EducationResponse> getEducations(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public EducationResponse getEducationById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public EducationResponse create(EducationRequest request) {
        var item = new Education();
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public EducationResponse update(Long id, EducationRequest request) {
        var item = find(id);
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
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
}
