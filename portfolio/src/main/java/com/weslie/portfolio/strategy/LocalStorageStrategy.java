package com.weslie.portfolio.strategy;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public class LocalStorageStrategy implements StorageStrategy {

    private final Path directory;

    public LocalStorageStrategy(Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.directory);
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
        check();
    }

    @Override
    public String provider() {
        return "local";
    }

    @Override
    public void check() {
        if (!Files.isDirectory(directory, NOFOLLOW_LINKS)
                || !Files.isReadable(directory) || !Files.isWritable(directory)) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }

    @Override
    public void upload(UUID key, Resource content, MediaType type) {
        check();
        try {
            Path temp = Files.createTempFile(directory, "upload-", ".tmp");
            try {
                try (var input = content.getInputStream();
                     var output = Files.newOutputStream(temp, NOFOLLOW_LINKS)) {
                    input.transferTo(output);
                }
                Files.move(temp, directory.resolve(key.toString()));
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (FileAlreadyExistsException ex) {
            throw new ApiException(ErrorCode.CONFLICT);
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }

    @Override
    public void download(UUID key, OutputStream output) {
        check();
        try (var input = Files.newInputStream(directory.resolve(key.toString()), NOFOLLOW_LINKS)) {
            input.transferTo(output);
        } catch (NoSuchFileException ex) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }

    @Override
    public void delete(UUID key) {
        check();
        try {
            Files.deleteIfExists(directory.resolve(key.toString()));
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }
}
