package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.project.ProjectRequest;
import com.weslie.portfolio.dto.project.ProjectResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Project;
import com.weslie.portfolio.model.Technology;
import com.weslie.portfolio.repository.ProjectRepo;
import com.weslie.portfolio.repository.TechnologyRepo;
import com.weslie.portfolio.validation.MediaValidator;
import com.weslie.portfolio.validation.PageValidator;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProjectService {

    private final ProjectRepo repo;
    private final TechnologyRepo technologies;
    private final MediaValidator media;

    public PageResponse<ProjectResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public ProjectResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public ProjectResponse create(ProjectRequest request) {
        var item = new Project();
        item.setStatus("DRAFT");
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public ProjectResponse update(Long id, ProjectRequest request) {
        var item = findLocked(id);
        editable(item);
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public void delete(Long id) {
        var item = findLocked(id);
        editable(item);
        repo.delete(item);
        repo.flush();
    }

    @Transactional
    public ProjectResponse publish(Long id) {
        var item = findLocked(id);
        if ("PUBLISHED".equals(item.getStatus())) {
            return response(item);
        }
        editable(item);
        if (item.getImage() != null) {
            media.image(item.getImage().getId());
        }
        item.setStatus("PUBLISHED");
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public ProjectResponse unpublish(Long id) {
        var item = findLocked(id);
        if ("DRAFT".equals(item.getStatus())) {
            return response(item);
        }
        if (!"PUBLISHED".equals(item.getStatus())) {
            throw new ApiException(ErrorCode.CONFLICT, "Only published projects can be unpublished");
        }
        item.setStatus("DRAFT");
        return response(repo.saveAndFlush(item));
    }

    private Project findLocked(Long id) {
        return repo.findLocked(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private Project find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void editable(Project item) {
        if (!"DRAFT".equals(item.getStatus())) {
            throw new ApiException(ErrorCode.CONFLICT, "Only draft projects can be modified");
        }
    }

    private void apply(Project item, ProjectRequest request) {
        item.setTitle(request.title().strip());
        item.setSlug(request.slug());
        item.setDescription(request.description());
        item.setGithubUrl(request.githubUrl());
        item.setLiveUrl(request.liveUrl());
        item.setImage(media.image(request.imageId()));
        item.setDisplayOrder(request.displayOrder());
        item.setTechnologies(technologySet(request.technologyIds()));
    }

    private ProjectResponse response(Project item) {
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
}
