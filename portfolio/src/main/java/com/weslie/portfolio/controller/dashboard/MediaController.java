package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.media.DownloadedFile;
import com.weslie.portfolio.dto.media.MediaCleanupResponse;
import com.weslie.portfolio.dto.media.MediaPageResponse;
import com.weslie.portfolio.dto.media.MediaResponse;
import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.service.BlobService;
import com.weslie.portfolio.service.dashboard.MediaDeletionService;
import com.weslie.portfolio.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class MediaController {

    private final BlobService blobService;
    private final MediaService mediaService;
    private final MediaDeletionService deletionService;

    @PostMapping(value = APIConstants.Media.UPLOAD, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaResponse> uploadFile(@RequestPart("file") MultipartFile file) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(mediaService.upload(file));
    }

    @GetMapping(APIConstants.Media.STORAGE_CHECK)
    public ResponseEntity<StorageStatus> checkStorage() {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(blobService.check());
    }

    @GetMapping(APIConstants.MEDIA)
    public ResponseEntity<MediaPageResponse> getFiles(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(mediaService.list(page, size));
    }

    @GetMapping(APIConstants.Media.GET_FILE_BY_ID)
    public ResponseEntity<MediaResponse> getFileById(@PathVariable Long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(mediaService.get(id));
    }

    @GetMapping(APIConstants.Media.DOWNLOAD_FILE_BY_ID)
    public ResponseEntity<byte[]> downloadFileById(@PathVariable Long id) {
        return mediaService.file(mediaService.download(id), false);
    }

    @DeleteMapping(APIConstants.Media.DELETE_FILE_BY_ID)
    public ResponseEntity<Void> deleteFileById(@PathVariable Long id) {
        deletionService.delete(id);
        return ResponseEntity
                .noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping(APIConstants.Media.CLEANUP)
    public ResponseEntity<MediaCleanupResponse> cleanup(@RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(deletionService.cleanup(limit));
    }

    @GetMapping({APIConstants.PUBLIC_MEDIA + "/{id}", APIConstants.LEGACY_PUBLIC_MEDIA + "/{id}"})
    public ResponseEntity<byte[]> publicFile(@PathVariable Long id) {
        DownloadedFile file = mediaService.publicFile(id);
        return mediaService.file(file, !MediaType.APPLICATION_PDF.equals(file.contentType()));
    }


}
