package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.resume.ResumeRequest;
import com.weslie.portfolio.dto.resume.ResumeResponse;
import com.weslie.portfolio.service.dashboard.ResumeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.RESUME)
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService service;

    @GetMapping
    public ResponseEntity<PageResponse<ResumeResponse>> getResumes(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getResumes(page, size));
    }

    @GetMapping(APIConstants.Resume.GET_RESUME_BY_ID)
    public ResponseEntity<ResumeResponse> getResumeById(@PathVariable Long id) {
        return ResponseEntity.
                ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getResumeById(id));
    }

    @PostMapping
    public ResponseEntity<ResumeResponse> create(@Valid @RequestBody ResumeRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ResumeResponse> update(@PathVariable Long id, @Valid @RequestBody ResumeRequest request) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.update(id, request));
    }

    @PostMapping(APIConstants.Resume.ACTIVATE_RESUME_BY_ID)
    public ResponseEntity<ResumeResponse> activateResumeById(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.activate(id));
    }

    @PostMapping(APIConstants.Resume.DEACTIVATE_RESUME_BY_ID)
    public ResponseEntity<ResumeResponse> deactivate(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.deactivate(id));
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
