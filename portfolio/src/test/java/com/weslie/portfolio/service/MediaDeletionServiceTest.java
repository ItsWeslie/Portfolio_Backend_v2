package com.weslie.portfolio.service;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.MediaDeletion;
import com.weslie.portfolio.repository.MediaAssetRepo;
import com.weslie.portfolio.repository.MediaDeletionRepo;
import com.weslie.portfolio.service.dashboard.MediaDeletionService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MediaDeletionServiceTest {

    private static final long ID = 41L;
    private final String key = UUID.randomUUID().toString();
    private final BlobService blobs = mock(BlobService.class);
    private final MediaAssetRepo assets = mock(MediaAssetRepo.class);
    private final MediaDeletionRepo deletions = mock(MediaDeletionRepo.class);
    private final MediaDeletion task = mock(MediaDeletion.class);
    private final MediaDeletionService service = new MediaDeletionService(blobs, assets, deletions);

    @Test
    void queuesDurablyBeforeDeletingStorageAndFinishingTask() {
        when(task.getObjectKey()).thenReturn(key);
        when(deletions.findById(ID)).thenReturn(Optional.empty(), Optional.of(task));
        when(assets.queueDeletion(eq(ID), any(Instant.class), eq(true))).thenReturn(1);

        service.delete(ID);

        var order = inOrder(assets, deletions, blobs);
        order.verify(deletions).findById(ID);
        order.verify(assets).queueDeletion(eq(ID), any(Instant.class), eq(true));
        order.verify(deletions).findById(ID);
        order.verify(blobs).delete(key);
        order.verify(deletions).finish(ID);
    }

    @Test
    void databaseFailureBeforeQueueCommitNeverTouchesStorage() {
        when(deletions.findById(ID)).thenReturn(Optional.empty());
        var error = new DataAccessResourceFailureException("test database failure");
        when(assets.queueDeletion(eq(ID), any(Instant.class), eq(true))).thenThrow(error);

        assertSame(error, assertThrows(DataAccessResourceFailureException.class, () -> service.delete(ID)));
        verifyNoInteractions(blobs);
        verify(deletions, never()).finish(anyLong());
    }

    @Test
    void storageFailureRetainsRetryTask() {
        when(task.getObjectKey()).thenReturn(key);
        when(deletions.findById(ID)).thenReturn(Optional.of(task));
        var failure = new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        doThrow(failure).when(blobs).delete(key);

        assertSame(failure, assertThrows(ApiException.class, () -> service.delete(ID)));
        verify(deletions, never()).finish(anyLong());
        verifyNoInteractions(assets);
    }

    @Test
    void failureAfterStorageDeletionCanRetryWithoutRecreatingMetadata() {
        when(task.getObjectKey()).thenReturn(key);
        when(deletions.findById(ID)).thenReturn(Optional.of(task));
        when(deletions.finish(ID))
                .thenThrow(new DataAccessResourceFailureException("test commit failure"))
                .thenReturn(1);

        assertThrows(DataAccessResourceFailureException.class, () -> service.delete(ID));
        assertDoesNotThrow(() -> service.delete(ID));
        verify(blobs, times(2)).delete(key);
        verify(deletions, times(2)).finish(ID);
        verifyNoInteractions(assets);
    }

    @Test
    void batchCannotDeleteAReadyAssetEvenIfSelectionBecameStale() {
        when(deletions.cleanupIds(any(Instant.class), eq(10))).thenReturn(List.of(ID));
        when(deletions.findById(ID)).thenReturn(Optional.empty());
        when(assets.existsById(ID)).thenReturn(true);

        var result = service.cleanup(10);
        assertEquals(1, result.attempted());
        assertEquals(0, result.deleted());
        assertEquals(1, result.failed());
        assertEquals("CONFLICT", result.items().getFirst().errorCode());
        verify(assets).queueDeletion(eq(ID), any(Instant.class), eq(false));
        verifyNoInteractions(blobs);
    }
}
