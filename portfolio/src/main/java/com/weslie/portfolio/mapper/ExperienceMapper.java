package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.experience.ExperienceRequest;
import com.weslie.portfolio.dto.experience.ExperienceResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Experience;
import org.springframework.stereotype.Component;

@Component
public class ExperienceMapper {

    public void apply(Experience item, ExperienceRequest request) {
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

    public ExperienceResponse response(Experience item) {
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
