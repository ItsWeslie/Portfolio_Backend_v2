package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.technology.TechnologyRequest;
import com.weslie.portfolio.dto.technology.TechnologyResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.TechnologyMapper;
import com.weslie.portfolio.model.Technology;
import com.weslie.portfolio.repository.TechnologyRepo;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechnologyService {

    private final TechnologyRepo repo;
    private final TechnologyMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<TechnologyResponse> getTechnologies(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public TechnologyResponse getTechnologyById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public TechnologyResponse create(TechnologyRequest request) {
        var item = new Technology();
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public TechnologyResponse update(Long id, TechnologyRequest request) {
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

    private Technology find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }
}
