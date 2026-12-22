package com.weslie.portfolio.controller;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.media.DownloadedFile;
import com.weslie.portfolio.dto.media.MediaCleanupResponse;
import com.weslie.portfolio.dto.media.MediaPageResponse;
import com.weslie.portfolio.dto.media.MediaResponse;
import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.service.BlobService;
import com.weslie.portfolio.service.MediaDeletionService;
import com.weslie.portfolio.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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

import java.nio.charset.StandardCharsets;

@RestController
@RequiredArgsConstructor
public class MediaController {

    private final BlobService blobService;
    private final MediaService mediaService;
    private final MediaDeletionService deletionService;

    @PostMapping(value = APIConstants.MEDIA + "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaResponse> upload(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(mediaService.upload(file));
    }

    @GetMapping(APIConstants.MEDIA + "/storage/check")
    public ResponseEntity<StorageStatus> check() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(blobService.check());
    }

    @GetMapping(APIConstants.MEDIA)
    public ResponseEntity<MediaPageResponse> list(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(mediaService.list(page, size));
    }

    @GetMapping(APIConstants.MEDIA + "/{id}")
    public ResponseEntity<MediaResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(mediaService.get(id));
    }

    @GetMapping(APIConstants.MEDIA + "/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        return file(mediaService.download(id), false);
    }

    @DeleteMapping(APIConstants.MEDIA + "/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        deletionService.delete(id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping(APIConstants.MEDIA + "/cleanup")
    public ResponseEntity<MediaCleanupResponse> cleanup(@RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(deletionService.cleanup(limit));
    }

    @GetMapping({APIConstants.PUBLIC_MEDIA + "/{id}", APIConstants.LEGACY_PUBLIC_MEDIA + "/{id}"})
    public ResponseEntity<byte[]> publicFile(@PathVariable Long id) {
        DownloadedFile file = mediaService.publicFile(id);
        return file(file, !MediaType.APPLICATION_PDF.equals(file.contentType()));
    }

    private ResponseEntity<byte[]> file(DownloadedFile file, boolean inline) {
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
