package com.weslie.portfolio.service.dashboard;

import com.weslie.portfolio.dto.media.MediaCleanupResponse;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.repository.MediaAssetRepo;
import com.weslie.portfolio.repository.MediaDeletionRepo;
import com.weslie.portfolio.service.BlobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;

@Service
@RequiredArgsConstructor
@Slf4j
public class MediaDeletionService {

    private final BlobService blobs;
    private final MediaAssetRepo assets;
    private final MediaDeletionRepo deletions;

    // Commit the metadata removal and the retry record before contacting storage.
    // The entire operation must not run in one database transaction.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void delete(Long id) {
        remove(id, true);
    }

    private void remove(Long id, boolean allowReady) {
        if (id == null || id <= 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Invalid media ID");
        }

        var task = deletions.findById(id);
        if (task.isEmpty()) {
            try {
                assets.queueDeletion(id, cutoff(), allowReady);
            } catch (DataIntegrityViolationException ex) {
                if (ex.getMostSpecificCause() instanceof SQLException sql && "23503".equals(sql.getSQLState())) {
                    throw new ApiException(ErrorCode.CONFLICT, "Media is referenced by portfolio content");
                }
                throw ex;
            }
            task = deletions.findById(id);
        }

        if (task.isEmpty()) {
            if (assets.existsById(id)) {
                throw new ApiException(ErrorCode.CONFLICT, "Media is not eligible for deletion");
            }
            // Already deleted (or unknown). Repeat requests have the same effect.
            return;
        }

        // If storage fails or the final database commit fails, the task remains retryable.
        // The generated object key is never reused, and deleting an absent object succeeds.
        blobs.delete(task.get().getObjectKey());
        deletions.finish(id);
        log.info("Media deletion completed mediaId={}", id);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MediaCleanupResponse cleanup(int limit) {
        if (limit < 1 || limit > 20) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Cleanup limit must be between 1 and 20");
        }

        var items = new ArrayList<MediaCleanupResponse.Result>();
        int deleted = 0;
        for (Long id : deletions.cleanupIds(cutoff(), limit)) {
            try {
                remove(id, false);
                items.add(new MediaCleanupResponse.Result(id, true, null));
                deleted++;
            } catch (ApiException ex) {
                items.add(new MediaCleanupResponse.Result(id, false, ex.code().name()));
            }
        }
        int failed = items.size() - deleted;
        if (failed > 0) {
            log.warn("Media cleanup completed requested={} deleted={} failed={}", items.size(), deleted, failed);
        } else {
            log.info("Media cleanup completed requested={} deleted={} failed={}", items.size(), deleted, failed);
        }
        return new MediaCleanupResponse(items.size(), deleted, failed, items);
    }

    private Instant cutoff() {
        // A timeout may leave an upstream upload finishing after the application reported failure.
        // Allow a grace period and never automatically remove a PENDING upload.
        return Instant.now().minus(1, ChronoUnit.HOURS);
    }
}
