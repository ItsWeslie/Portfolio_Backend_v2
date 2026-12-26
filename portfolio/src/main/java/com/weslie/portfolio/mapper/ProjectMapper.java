package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.project.ProjectRequest;
import com.weslie.portfolio.dto.project.ProjectResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Project;
import com.weslie.portfolio.model.Technology;
import com.weslie.portfolio.repository.TechnologyRepo;
import com.weslie.portfolio.validation.MediaValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class ProjectMapper {

    private final MediaValidator media;
    private final TechnologyRepo technologies;

    private Set<Technology> technologySet(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new LinkedHashSet<>();
        }
        var result = technologies.findAllById(ids);
        if (result.size() != ids.size()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "One or more technologies were not found");
        }
        return new LinkedHashSet<>(result);
    }

    public void apply(Project item, ProjectRequest request) {
        item.setTitle(request.title().strip());
        item.setSlug(request.slug());
        item.setDescription(request.description());
        item.setGithubUrl(request.githubUrl());
        item.setLiveUrl(request.liveUrl());
        item.setImage(media.image(request.imageId()));
        item.setDisplayOrder(request.displayOrder());
        item.setTechnologies(technologySet(request.technologyIds()));
    }

    public ProjectResponse response(Project item) {
        return new ProjectResponse(item.getId(),
                item.getTitle(),
                item.getSlug(),
                item.getDescription(),
                item.getGithubUrl(),
                item.getLiveUrl(),
                item.getImage() == null ? null : item.getImage().getId(),
                item.getDisplayOrder(),
                item.getTechnologies().stream().map(Technology::getId).sorted().toList(),
                item.getStatus(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

}
