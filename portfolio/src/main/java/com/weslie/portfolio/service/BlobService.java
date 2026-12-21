package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.strategy.StorageStrategy;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BlobService {

    private final StorageStrategy storage;

    public StorageStatus check() {
        storage.check();
        return new StorageStatus(storage.provider(), true);
    }

    public String upload(Resource content, MediaType type) {
        UUID key = UUID.randomUUID();
        storage.upload(key, content, type);
        return key.toString();
    }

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
