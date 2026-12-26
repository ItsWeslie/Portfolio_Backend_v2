package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.resume.ResumeRequest;
import com.weslie.portfolio.dto.resume.ResumeResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.ResumeMapper;
import com.weslie.portfolio.model.Resume;
import com.weslie.portfolio.repository.ResumeRepo;
import com.weslie.portfolio.validation.MediaValidator;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ResumeService {

    private final ResumeRepo repo;
    private final MediaValidator media;
    private final ResumeMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<ResumeResponse> getResumes(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public ResumeResponse getResumeById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public ResumeResponse create(ResumeRequest request) {
        var item = new Resume();
        item.setActive(false);
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public ResumeResponse update(Long id, ResumeRequest request) {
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
    public ResumeResponse activate(Long id) {

        var versions = repo.lockAll();
        var item = versions
                .stream()
                .filter(version -> version
                        .getId()
                        .equals(id))
                        .findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));

        media.resume(item.getDocument().getId());
        // Clear the previous active version before setting the next one. Both
        // changes commit together, with a unique index as the final safeguard.
        for (var version : versions) {
            if (version.isActive() && !version.getId().equals(id)) {
                version.setActive(false);
            }
        }
        repo.flush();
        if (!item.isActive()) {
            item.setActive(true);
        }
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public ResumeResponse deactivate(Long id) {
        var item = findLocked(id);
        if (item.isActive()) {
            item.setActive(false);
            return mapper.response(repo.saveAndFlush(item));
        }
        return mapper.response(item);
    }

    private Resume findLocked(Long id) {
        return repo.findLocked(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private Resume find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void editable(Resume item) {
        if (item.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "An active resume cannot be modified");
        }
    }
}
