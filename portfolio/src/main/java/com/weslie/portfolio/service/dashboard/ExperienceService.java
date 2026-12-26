package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.experience.ExperienceRequest;
import com.weslie.portfolio.dto.experience.ExperienceResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.ExperienceMapper;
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
    private final ExperienceMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<ExperienceResponse> getExperiences(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public ExperienceResponse getExperienceById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public ExperienceResponse create(ExperienceRequest request) {
        var item = new Experience();
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public ExperienceResponse update(Long id, ExperienceRequest request) {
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

    private Experience find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }


}
