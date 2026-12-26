package com.weslie.portfolio.strategy;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.service.BlobService;
import com.weslie.portfolio.validation.FileValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_PDF;

class LocalStorageStrategyTest {

    private static final byte[] DATA = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    @TempDir
    Path temp;

    private Path root;
    private LocalStorageStrategy storage;
    private BlobService service;

    @BeforeEach
    void setup() {
        root = temp.resolve("storage");
        storage = new LocalStorageStrategy(root);
        service = new BlobService(storage, new FileValidator("10MB"));
    }

    @Test
    void generatesUniqueKeysStreamsAndDeletes() {
        var file = new MockMultipartFile("file", "Resume.PDF", "application/pdf", DATA);
        var uploaded = service.upload(file);
        String first = uploaded.objectKey();
        String second = service.upload(file).objectKey();
        assertEquals("Resume.pdf", uploaded.fileName());
        assertEquals("application/pdf", uploaded.contentType());
        assertEquals(DATA.length, uploaded.fileSize());
        assertNotEquals(first, second);
        assertEquals(first, UUID.fromString(first).toString());
        var output = new ByteArrayOutputStream();
        service.download(first, output);
        assertArrayEquals(DATA, output.toByteArray());
        service.delete(first);
        service.delete(first);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(ApiException.class,
                () -> service.download(first, output)).code());
        assertTrue(Files.exists(root.resolve(second)));
    }

    @Test
    void duplicateKeyDoesNotReplaceExistingFile() throws IOException {
        String key = service.upload(new MockMultipartFile("file", "resume.pdf", "application/pdf", DATA)).objectKey();
        var replacement = new ByteArrayResource(new byte[]{42});
        assertEquals(ErrorCode.CONFLICT, assertThrows(ApiException.class,
                () -> storage.upload(UUID.fromString(key), replacement, APPLICATION_PDF)).code());
        assertArrayEquals(DATA, Files.readAllBytes(root.resolve(key)));
        try (var files = Files.list(root)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void failedUploadLeavesNoPartialFile() throws IOException {
        var stream = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("failed source");
            }
        };
        assertEquals(ErrorCode.STORAGE_UNAVAILABLE, assertThrows(ApiException.class,
                () -> storage.upload(UUID.randomUUID(), new InputStreamResource(stream), APPLICATION_PDF)).code());
        try (var files = Files.list(root)) {
            assertEquals(0, files.count());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"../outside", "https://example.org/file", "1-2-3-4-5", "image.jpg", ""})
    void rejectsUserPathsAndNonCanonicalKeys(String key) {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.download(key, new ByteArrayOutputStream())).code());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(ApiException.class, () -> service.delete(key)).code());
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void doesNotFollowSymbolicLinks() throws IOException {
        Path outside = Files.write(temp.resolve("outside"), DATA);
        String key = UUID.randomUUID().toString();
        Files.createSymbolicLink(root.resolve(key), outside);
        var output = new ByteArrayOutputStream();
        assertThrows(ApiException.class, () -> service.download(key, output));
        assertEquals(0, output.size());
        service.delete(key);
        assertArrayEquals(DATA, Files.readAllBytes(outside));
    }
}
