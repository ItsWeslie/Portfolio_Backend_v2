package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.profile.SocialLinkRequest;
import com.weslie.portfolio.dto.profile.SocialLinkResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.SocialLinkMapper;
import com.weslie.portfolio.model.SocialLink;
import com.weslie.portfolio.repository.SocialLinkRepo;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SocialLinkService {

    private final SocialLinkRepo repo;
    private final SocialLinkMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<SocialLinkResponse> getSocialLinks(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public SocialLinkResponse getSocialLinkById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public SocialLinkResponse create(SocialLinkRequest request) {
        var item = new SocialLink();
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public SocialLinkResponse update(Long id, SocialLinkRequest request) {
        var item = find(id);
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public void delete(Long id) {
        var item = find(id);
        repo.delete(item);
        repo.flush();
    }

    private SocialLink find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }
}
