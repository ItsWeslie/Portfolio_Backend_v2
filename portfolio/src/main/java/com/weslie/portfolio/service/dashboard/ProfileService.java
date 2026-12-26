package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.profile.ProfileRequest;
import com.weslie.portfolio.dto.profile.ProfileResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.mapper.ProfileMapper;
import com.weslie.portfolio.model.Profile;
import com.weslie.portfolio.repository.ProfileRepo;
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
    private final ProfileMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<ProfileResponse> getProfiles(int page, int size) {
        var request = PageValidator.request(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(repo.findAll(request).map(mapper::response));
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfileById(Long id) {
        return mapper.response(find(id));
    }

    @Transactional
    public ProfileResponse create(ProfileRequest request) {
        var item = new Profile();
        mapper.apply(item, request);
        return mapper.response(repo.saveAndFlush(item));
    }

    @Transactional
    public ProfileResponse update(Long id, ProfileRequest request) {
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

    private Profile find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

}
