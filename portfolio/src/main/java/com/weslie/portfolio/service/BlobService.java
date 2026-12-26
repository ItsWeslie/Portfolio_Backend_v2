package com.weslie.portfolio.service;

import com.weslie.portfolio.dto.media.DownloadedFile;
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
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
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

        storage.upload(
                prepared.key(),
                prepared.content(),
                metadata.contentType());

        return new UploadedFile(
                prepared.key().toString(),
                metadata.fileName(),
                metadata.contentType().toString(),
                metadata.fileSize());
    }

    record PreparedUpload(UUID key, FileValidator.Metadata metadata, Resource content) {}

    public void download(String objectKey, OutputStream output) {
        storage.download(key(objectKey), output);
    }

    public DownloadedFile download(String objectKey, String fileName, String contentType, long fileSize) {

        var metadata = fileValidator.stored(fileName, contentType, fileSize);
        UUID storageKey = key(objectKey);

        // Files are small. Buffer only the validated size so storage failures can return JSON
        // before any binary response is committed.
        ByteBuffer buffer = ByteBuffer.allocate((int) metadata.fileSize());

        try {

            storage.download(storageKey, new OutputStream() {

                @Override
                public void write(int value) {
                    buffer.put((byte) value);
                }

                @Override
                public void write(byte[] bytes, int offset, int length) {
                    buffer.put(bytes, offset, length);
                }
            });

        } catch (BufferOverflowException ex) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }

        if (buffer.hasRemaining()) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }

        fileValidator.checkStoredContent(metadata, buffer.array());

        return new DownloadedFile(metadata.fileName(), metadata.contentType(), buffer.array());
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
