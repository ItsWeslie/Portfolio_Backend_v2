package com.weslie.portfolio.service;

import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.enums.MediaVisibility;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.MediaAsset;
import com.weslie.portfolio.repository.MediaAssetRepo;
import com.weslie.portfolio.strategy.StorageStrategy;
import com.weslie.portfolio.validation.FileValidator;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_PDF;

class MediaServiceTest {

    private static final long ID = 41L;
    private static final byte[] DATA = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    private final StorageStrategy storage = mock(StorageStrategy.class);
    private final MediaAssetRepo assets = mock(MediaAssetRepo.class);
    private final MediaService service = new MediaService(
            new BlobService(storage, new FileValidator("1KB")), assets);

    private UUID reservedKey;

    @Test
    void successfulUploadPersistsPrivatePendingBeforeWritingAndThenBecomesReady() throws Exception {
        reservePending();
        when(assets.transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.READY), any())).thenReturn(1);

        var result = service.upload(file());

        var ordered = inOrder(assets, storage);
        ordered.verify(assets).saveAndFlush(any());
        var resource = org.mockito.ArgumentCaptor.forClass(Resource.class);
        ordered.verify(storage).upload(eq(reservedKey), resource.capture(), eq(APPLICATION_PDF));
        ordered.verify(assets).transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.READY), any());
        ordered.verifyNoMoreInteractions();
        try (var input = resource.getValue().getInputStream()) {
            assertArrayEquals(DATA, input.readAllBytes());
        }
        assertEquals(ID, result.id());
        assertEquals("Resume.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType());
        assertEquals(DATA.length, result.fileSize());
        assertEquals(MediaStatus.READY, result.status());
        assertEquals(MediaVisibility.PRIVATE, result.visibility());
        assertNotNull(result.createdAt());
        assertNotNull(result.updatedAt());
    }

    @Test
    void invalidUploadCreatesNoMetadataOrBlob() {
        var invalid = new MockMultipartFile("file", "resume.pdf", "application/pdf", new byte[]{1, 2, 3});
        var error = assertThrows(ApiException.class, () -> service.upload(invalid));
        assertEquals(ErrorCode.INVALID_FILE, error.code());
        verifyNoInteractions(assets, storage);
    }

    @Test
    void initialDatabaseFailurePreventsAnyStorageWrite() {
        when(assets.saveAndFlush(any())).thenThrow(new DataAccessResourceFailureException("test database offline"));
        assertThrows(DataAccessResourceFailureException.class, () -> service.upload(file()));
        verifyNoInteractions(storage);
        verify(assets, never()).transition(anyLong(), any(), any(), any());
    }

    @Test
    void storageFailureMarksReservedRecordFailed() {
        reservePending();
        var failure = new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        doThrow(failure).when(storage).upload(any(), any(), any());

        assertSame(failure, assertThrows(ApiException.class, () -> service.upload(file())));
        verify(assets).transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.FAILED), any());
        verify(assets, never()).transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.READY), any());
        verify(storage).upload(eq(reservedKey), any(), eq(APPLICATION_PDF));
        verify(storage, never()).delete(any());
    }

    @Test
    void completionFailureTracksTheObjectForReconciliation() {
        reservePending();
        var failure = new DataAccessResourceFailureException("test commit failure");
        when(assets.transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.READY), any())).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class, () -> service.upload(file())));
        verify(storage).upload(eq(reservedKey), any(), eq(APPLICATION_PDF));
        verify(assets).transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.FAILED), any());
        // An ambiguous commit must never cause deletion of an object which may already be READY.
        verify(storage, never()).delete(any());
    }

    @Test
    void unavailableDatabaseDoesNotMaskStorageFailure() {
        reservePending();
        var failure = new ApiException(ErrorCode.STORAGE_ACCESS_DENIED);
        doThrow(failure).when(storage).upload(any(), any(), any());
        when(assets.transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.FAILED), any()))
                .thenThrow(new DataAccessResourceFailureException("test database offline"));
        assertSame(failure, assertThrows(ApiException.class, () -> service.upload(file())));
        verify(storage, never()).delete(any());
    }

    @Test
    void unexpectedStatusChangeCannotBeReportedAsSuccessfulUpload() {
        reservePending();
        when(assets.transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.READY), any())).thenReturn(0);
        var error = assertThrows(ApiException.class, () -> service.upload(file()));
        assertEquals(ErrorCode.CONFLICT, error.code());
        verify(assets).transition(eq(ID), eq(MediaStatus.PENDING), eq(MediaStatus.FAILED), any());
    }

    @Test
    void deniedPublicRequestsNeverContactStorage() {
        when(assets.findPublicFile(ID)).thenReturn(Optional.empty());
        var failure = assertThrows(ApiException.class, () -> service.publicFile(ID));
        assertEquals(ErrorCode.NOT_FOUND, failure.code());
        verify(assets).findPublicFile(ID);
        verifyNoInteractions(storage);
    }

    private void reservePending() {
        when(assets.saveAndFlush(any(MediaAsset.class))).thenAnswer(invocation -> {
            MediaAsset asset = invocation.getArgument(0);
            assertEquals(MediaStatus.PENDING, asset.getStatus());
            assertEquals(MediaVisibility.PRIVATE, asset.getVisibility());
            assertEquals("Resume.pdf", asset.getFileName());
            assertEquals(DATA.length, asset.getFileSize().longValue());
            reservedKey = UUID.fromString(asset.getObjectKey());
            asset.setId(ID);
            asset.setCreatedAt(Instant.now());
            asset.setUpdatedAt(asset.getCreatedAt());
            return asset;
        });
    }

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "Resume.PDF", "application/octet-stream", DATA);
    }
}
