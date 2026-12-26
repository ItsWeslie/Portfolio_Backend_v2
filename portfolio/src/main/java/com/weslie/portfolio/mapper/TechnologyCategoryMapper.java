package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.technology.TechnologyCategoryRequest;
import com.weslie.portfolio.dto.technology.TechnologyCategoryResponse;
import com.weslie.portfolio.model.TechnologyCategory;
import org.springframework.stereotype.Component;

@Component
public class TechnologyCategoryMapper {

    public void apply(TechnologyCategory item, TechnologyCategoryRequest request) {
        item.setName(request.name().strip());
        item.setDisplayOrder(request.displayOrder());
    }

    public TechnologyCategoryResponse response(TechnologyCategory item) {
        return new TechnologyCategoryResponse(item.getId(),
                item.getName(),
                item.getDisplayOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

}
