package com.weslie.portfolio.validation;

import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.MediaAsset;
import com.weslie.portfolio.repository.MediaAssetRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class MediaValidator {

    private static final Set<String> IMAGES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private final MediaAssetRepo assets;

    public MediaAsset image(Long id) {
        if (id == null) {
            return null;
        }
        var asset = ready(id);
        if (!IMAGES.contains(asset.getContentType())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "An image is required");
        }
        return asset;
    }

    public MediaAsset certificate(Long id) {
        if (id == null) {
            return null;
        }
        var asset = ready(id);
        if (!IMAGES.contains(asset.getContentType()) && !"application/pdf".equals(asset.getContentType())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "An image or PDF is required");
        }
        return asset;
    }

    public MediaAsset resume(Long id) {
        if (id == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "A resume document is required");
        }
        var asset = ready(id);
        if (!"application/pdf".equals(asset.getContentType())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "A PDF resume is required");
        }
        return asset;
    }

    private MediaAsset ready(Long id) {
        var asset = assets.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Media not found"));
        if (asset.getStatus() != MediaStatus.READY) {
            throw new ApiException(ErrorCode.CONFLICT, "Media is not ready");
        }
        return asset;
    }
}
