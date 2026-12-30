package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.media.DownloadedFile;
import com.weslie.portfolio.dto.media.MediaPageResponse;
import com.weslie.portfolio.dto.media.MediaResponse;
import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.enums.MediaVisibility;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.MediaAsset;
import com.weslie.portfolio.repository.MediaAssetRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class MediaService {

    private final BlobService blobs;
    private final MediaAssetRepo assets;

    // Commit the pending record before external I/O. Each repository write has its own transaction.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MediaResponse upload(MultipartFile file) {

        var prepared = blobs.prepare(file);
        var metadata = prepared.metadata();

        MediaAsset asset = assets.saveAndFlush(MediaAsset
                .builder()
                .objectKey(prepared.key().toString())
                .fileName(metadata.fileName())
                .contentType(metadata.contentType().toString())
                .fileSize(metadata.fileSize())
                .status(MediaStatus.PENDING)
                .visibility(MediaVisibility.PRIVATE)
                .build());

        try {
            blobs.upload(prepared);

            Instant updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

            if (assets.transition(asset.getId(), MediaStatus.PENDING, MediaStatus.READY, updatedAt) != 1) {
                throw new ApiException(ErrorCode.CONFLICT, "Upload is no longer pending");
            }
            asset.setStatus(MediaStatus.READY);
            asset.setUpdatedAt(updatedAt);
            log.info("Media upload completed mediaId={} sizeBytes={} contentType={}",
                    asset.getId(), metadata.fileSize(), metadata.contentType());
            return toResponse(asset);
        } catch (RuntimeException ex) {
            markFailed(asset.getId());
            throw ex;
        }
    }

    public MediaPageResponse list(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Invalid page or size (size must be between 1 and 100)");
        }
        var result = assets.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));

        return new MediaPageResponse(
                result.getContent()
                        .stream()
                        .map(this::toResponse)
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    public MediaResponse get(Long id) {
        return toResponse(find(id));
    }

    public DownloadedFile download(Long id) {
        MediaAsset asset = find(id);
        if (asset.getStatus() != MediaStatus.READY) {
            throw new ApiException(ErrorCode.CONFLICT, "Media is not ready");
        }
        return download(asset);
    }

    public DownloadedFile publicFile(Long id) {
        MediaAsset asset = assets.findPublicFile(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        return download(asset);
    }

    private MediaAsset find(Long id) {
        return assets.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private DownloadedFile download(MediaAsset asset) {
        return blobs.download(
                asset.getObjectKey(),
                asset.getFileName(),
                asset.getContentType(),
                asset.getFileSize());
    }

    private void markFailed(Long id) {
        try {
            // A committed READY status must survive an ambiguous database commit failure.
            // Keep the object key even after failure for later cleanup or reconciliation.
            assets.transition(id, MediaStatus.PENDING, MediaStatus.FAILED, Instant.now());
        } catch (RuntimeException ex) {
            // If the database is down, the durable PENDING record still tracks the object.
            log.warn("Could not mark media upload failed: id={}, exception={}", id, ex.getClass().getName());
        }
    }

    private MediaResponse toResponse(MediaAsset asset) {
        return new MediaResponse(
                asset.getId(),
                asset.getFileName(),
                asset.getContentType(),
                asset.getFileSize(),
                asset.getStatus(),
                asset.getVisibility(),
                asset.getCreatedAt(),
                asset.getUpdatedAt());
    }

    public ResponseEntity<byte[]> file(DownloadedFile file, boolean inline) {
        var disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8).build();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(file.contentType())
                .contentLength(file.content().length)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }
}
