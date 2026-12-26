package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.project.ProjectRequest;
import com.weslie.portfolio.dto.project.ProjectResponse;
import com.weslie.portfolio.service.dashboard.ProjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.PROJECT)
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService service;

    @GetMapping
    public ResponseEntity<PageResponse<ProjectResponse>> getProjects(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getProjects(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProjectResponse> getProjectById(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getProjectById(id));
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody ProjectRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProjectResponse> update(@PathVariable Long id, @Valid @RequestBody ProjectRequest request) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.update(id, request));
    }

    @PostMapping(APIConstants.Project.PUBLISH)
    public ResponseEntity<ProjectResponse> publish(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.publish(id));
    }

    @PostMapping(APIConstants.Project.UNPUBLISH)
    public ResponseEntity<ProjectResponse> unpublish(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.unpublish(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity
                .noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
