package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.technology.TechnologyCategoryRequest;
import com.weslie.portfolio.dto.technology.TechnologyCategoryResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.TechnologyCategoryMapper;
import com.weslie.portfolio.model.TechnologyCategory;
import com.weslie.portfolio.repository.TechnologyCategoryRepo;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechnologyCategoryService {

    private final TechnologyCategoryRepo repo;
    private final TechnologyCategoryMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<TechnologyCategoryResponse> getTechnologyCategories(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public TechnologyCategoryResponse getTechnologyCategoryById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public TechnologyCategoryResponse create(TechnologyCategoryRequest request) {
        var item = new TechnologyCategory();
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public TechnologyCategoryResponse update(Long id, TechnologyCategoryRequest request) {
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

    private TechnologyCategory find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }


}
