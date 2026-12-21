package com.weslie.portfolio.controller;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.media.MediaResponse;
import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.service.BlobService;
import com.weslie.portfolio.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(APIConstants.MEDIA)
@RequiredArgsConstructor
public class MediaController {

    private final BlobService blobService;
    private final MediaService mediaService;

    @PostMapping(value = "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaResponse> upload(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(mediaService.upload(file));
    }

    @GetMapping("/storage/check")
    public ResponseEntity<StorageStatus> check() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(blobService.check());
    }
}
