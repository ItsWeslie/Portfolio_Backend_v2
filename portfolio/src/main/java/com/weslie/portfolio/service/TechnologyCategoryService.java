package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.technology.TechnologyCategoryRequest;
import com.weslie.portfolio.dto.technology.TechnologyCategoryResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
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

    public PageResponse<TechnologyCategoryResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public TechnologyCategoryResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public TechnologyCategoryResponse create(TechnologyCategoryRequest request) {
        var item = new TechnologyCategory();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public TechnologyCategoryResponse update(Long id, TechnologyCategoryRequest request) {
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

    private TechnologyCategory find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void apply(TechnologyCategory item, TechnologyCategoryRequest request) {
        item.setName(request.name().strip());
        item.setDisplayOrder(request.displayOrder());
    }

    private TechnologyCategoryResponse response(TechnologyCategory item) {
        return new TechnologyCategoryResponse(item.getId(),
                item.getName(),
                item.getDisplayOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
