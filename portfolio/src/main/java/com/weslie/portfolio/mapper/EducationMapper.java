package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.education.EducationRequest;
import com.weslie.portfolio.dto.education.EducationResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Education;
import org.springframework.stereotype.Component;

@Component
public class EducationMapper {

    public EducationResponse response(Education item) {
        return new EducationResponse(
                item.getId(),
                item.getInstitution(),
                item.getDegree(),
                item.getSpecialization(),
                item.getStartDate(),
                item.getEndDate(),
                item.getDescription(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

    public void apply(Education item, EducationRequest request) {
        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "End date must not precede start date");
        }
        item.setInstitution(request.institution().strip());
        item.setDegree(request.degree().strip());
        item.setSpecialization(request.specialization());
        item.setStartDate(request.startDate());
        item.setEndDate(request.endDate());
        item.setDescription(request.description());
    }

}
