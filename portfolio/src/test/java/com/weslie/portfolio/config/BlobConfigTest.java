package com.weslie.portfolio.config;

import com.weslie.portfolio.dto.media.StorageStatus;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.service.BlobService;
import com.weslie.portfolio.strategy.StorageStrategy;
import com.weslie.portfolio.validation.FileValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BlobConfigTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(BlobConfig.class, BlobService.class, FileValidator.class);

    @Test
    void defaultsToVercelWithoutFallingBackWhenTokenIsMissing(@TempDir Path temp) {
        var unused = temp.resolve("unused");
        context.withPropertyValues("studio.blob.token=", "studio.storage.local-directory=" + unused)
                .run(app -> {
                    assertEquals("vercel-blob", app.getBean(StorageStrategy.class).provider());
                    assertEquals(ErrorCode.STORAGE_NOT_CONFIGURED,
                            assertThrows(ApiException.class, app.getBean(BlobService.class)::check).code());
                    assertFalse(Files.exists(unused));
                });
    }

    @Test
    void usesLocalDirectoryOnlyWhenSelected(@TempDir Path temp) {
        Path root = temp.resolve("local");
        context.withPropertyValues("studio.storage.provider=local", "studio.storage.local-directory=" + root)
                .run(app -> {
                    assertFalse(app.containsBean("blobHttpClient"));
                    assertEquals(new StorageStatus("local", true), app.getBean(BlobService.class).check());
                    assertTrue(Files.isDirectory(root));
                });
    }

    @Test
    void rejectsUnknownProvider() {
        context.withPropertyValues("studio.storage.provider=unknown")
                .run(app -> assertNotNull(app.getStartupFailure()));
    }
}
