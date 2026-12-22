package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.profile.ProfileRequest;
import com.weslie.portfolio.dto.profile.ProfileResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Profile;
import com.weslie.portfolio.repository.ProfileRepo;
import com.weslie.portfolio.validation.MediaValidator;
import com.weslie.portfolio.validation.PageValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileService {

    private final ProfileRepo repo;
    private final MediaValidator media;

    public PageResponse<ProfileResponse> list(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(this::response));
    }

    public ProfileResponse get(Long id) {
        return response(find(id));
    }

    @Transactional
    public ProfileResponse create(ProfileRequest request) {
        var item = new Profile();
        apply(item, request);
        return response(repo.saveAndFlush(item));
    }

    @Transactional
    public ProfileResponse update(Long id, ProfileRequest request) {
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

    private Profile find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void apply(Profile item, ProfileRequest request) {
        item.setFullName(request.fullName().strip());
        item.setDesignation(request.designation());
        item.setBio(request.bio());
        item.setEmail(request.email());
        item.setLocation(request.location());
        item.setImage(media.image(request.imageId()));
    }

    private ProfileResponse response(Profile item) {
        return new ProfileResponse(item.getId(),
                item.getFullName(),
                item.getDesignation(),
                item.getBio(),
                item.getEmail(),
                item.getLocation(),
                item.getImage() == null ? null : item.getImage().getId(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
