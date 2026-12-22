package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.technology.TechnologyRequest;
import com.weslie.portfolio.dto.technology.TechnologyResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Technology;
import com.weslie.portfolio.repository.TechnologyCategoryRepo;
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
    private final TechnologyCategoryRepo categories;

    public PageResponse<TechnologyResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public TechnologyResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public TechnologyResponse create(TechnologyRequest request) {
        var item = new Technology();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public TechnologyResponse update(Long id, TechnologyRequest request) {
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

    private Technology find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void apply(Technology item, TechnologyRequest request) {
        item.setName(request.name().strip());
        item.setCategory(categories.findById(request.categoryId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Technology category not found")));
        item.setIconKey(request.iconKey());
        item.setDisplayOrder(request.displayOrder());
    }

    private TechnologyResponse response(Technology item) {
        return new TechnologyResponse(item.getId(),
                item.getName(),
                item.getCategory().getId(),
                item.getIconKey(),
                item.getDisplayOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
