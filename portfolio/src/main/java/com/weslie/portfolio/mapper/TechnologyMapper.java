package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.technology.TechnologyRequest;
import com.weslie.portfolio.dto.technology.TechnologyResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Technology;
import com.weslie.portfolio.repository.TechnologyCategoryRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TechnologyMapper {

    private final TechnologyCategoryRepo categories;

    public void apply(Technology item, TechnologyRequest request) {
        item.setName(request.name().strip());
        item.setCategory(categories.findById(request.categoryId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Technology category not found")));
        item.setIconKey(request.iconKey());
        item.setDisplayOrder(request.displayOrder());
    }

    public TechnologyResponse response(Technology item) {
        return new TechnologyResponse(item.getId(),
                item.getName(),
                item.getCategory().getId(),
                item.getIconKey(),
                item.getDisplayOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

}
