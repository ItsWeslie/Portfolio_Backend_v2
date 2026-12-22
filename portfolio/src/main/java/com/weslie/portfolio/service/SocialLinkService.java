package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.profile.SocialLinkRequest;
import com.weslie.portfolio.dto.profile.SocialLinkResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.SocialLink;
import com.weslie.portfolio.repository.ProfileRepo;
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
    private final ProfileRepo profiles;

    public PageResponse<SocialLinkResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by("displayOrder", "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public SocialLinkResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public SocialLinkResponse create(SocialLinkRequest request) {
        var item = new SocialLink();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public SocialLinkResponse update(Long id, SocialLinkRequest request) {
        var item = find(id);
        apply(item, request);
        return response(repo.saveAndFlush(item));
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

    private void apply(SocialLink item, SocialLinkRequest request) {
        item.setProfile(profiles.findById(request.profileId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found")));
        item.setPlatform(request.platform().strip());
        item.setUrl(request.url());
        item.setDisplayOrder(request.displayOrder());
    }

    private SocialLinkResponse response(SocialLink item) {
        return new SocialLinkResponse(item.getId(),
                item.getProfile().getId(),
                item.getPlatform(),
                item.getUrl(),
                item.getDisplayOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
