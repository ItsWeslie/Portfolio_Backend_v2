package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.dto.media.UploadedFile;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.strategy.StorageStrategy;
import com.weslie.portfolio.validation.FileValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.OutputStream;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BlobService {

    private final StorageStrategy storage;
    private final FileValidator fileValidator;

    public StorageStatus check() {
        storage.check();
        return new StorageStatus(storage.provider(), true);
    }

    PreparedUpload prepare(MultipartFile file) {
        var metadata = fileValidator.validate(file);
        return new PreparedUpload(UUID.randomUUID(), metadata, file.getResource());
    }

    public UploadedFile upload(MultipartFile file) {
        return upload(prepare(file));
    }

    UploadedFile upload(PreparedUpload prepared) {
        var metadata = prepared.metadata();
        storage.upload(prepared.key(), prepared.content(), metadata.contentType());
        return new UploadedFile(prepared.key().toString(), metadata.fileName(),
                metadata.contentType().toString(), metadata.fileSize());
    }

    record PreparedUpload(UUID key, FileValidator.Metadata metadata, Resource content) {}

    public void download(String objectKey, OutputStream output) {
        storage.download(key(objectKey), output);
    }

    public void delete(String objectKey) {
        storage.delete(key(objectKey));
    }

    private UUID key(String value) {
        if (value != null) {
            try {
                UUID key = UUID.fromString(value);
                if (key.toString().equals(value)) {
                    return key;
                }
            } catch (IllegalArgumentException ignored) {
                // Never forward arbitrary paths or URLs to a storage provider.
            }
        }
        throw new ApiException(ErrorCode.BAD_REQUEST, "Invalid storage key");
    }
}
