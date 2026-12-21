package com.weslie.portfolio.controller;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.service.BlobService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(APIConstants.MEDIA)
@RequiredArgsConstructor
public class MediaController {

    private final BlobService blobService;

    @GetMapping("/storage/check")
    public ResponseEntity<StorageStatus> check() {
        blobService.check();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new StorageStatus("vercel-blob", true));
    }
}
