package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.project.ProjectRequest;
import com.weslie.portfolio.dto.project.ProjectResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.ProjectMapper;
import com.weslie.portfolio.model.Project;
import com.weslie.portfolio.repository.ProjectRepo;
import com.weslie.portfolio.validation.MediaValidator;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProjectService {

    private final ProjectRepo repo;
    private final ProjectMapper mapper;
    private final MediaValidator media;


    @Transactional(readOnly = true)
    public PageResponse<ProjectResponse> getProjects(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public ProjectResponse create(ProjectRequest request) {
        var item = new Project();
        item.setStatus("DRAFT");
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public ProjectResponse update(Long id, ProjectRequest request) {
        var item = findLocked(id);
        editable(item);
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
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
            return mapper.response(item);
        }
        editable(item);
        if (item.getImage() != null) {
            media.image(item.getImage().getId());
        }
        item.setStatus("PUBLISHED");
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public ProjectResponse unpublish(Long id) {
        var item = findLocked(id);
        if ("DRAFT".equals(item.getStatus())) {
            return mapper.response(item);
        }
        if (!"PUBLISHED".equals(item.getStatus())) {
            throw new ApiException(ErrorCode.CONFLICT, "Only published projects can be unpublished");
        }
        item.setStatus("DRAFT");
        return mapper.response(repo.saveAndFlush(item));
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
}
