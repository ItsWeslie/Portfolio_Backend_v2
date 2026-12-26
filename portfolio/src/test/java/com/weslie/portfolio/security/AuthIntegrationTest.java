package com.weslie.portfolio.security;

import com.github.benmanes.caffeine.cache.LoadingCache;
import com.weslie.portfolio.config.AdminBootstrap;
import com.weslie.portfolio.config.RequestIdFilter;
import com.weslie.portfolio.config.TestContainerConfig;
import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.enums.MediaVisibility;
import com.weslie.portfolio.repository.MediaAssetRepo;
import com.weslie.portfolio.service.dashboard.ResumeService;
import io.github.bucket4j.Bucket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.http.ContentDisposition;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static com.weslie.portfolio.api.APIConstants.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "studio.allowed-origins=https://studio.example.org",
        "server.servlet.session.cookie.secure=true",
        "spring.session.timeout=30m",
        "studio.storage.provider=local",
        "spring.servlet.multipart.max-file-size=1KB",
        "spring.servlet.multipart.max-request-size=2KB"
})
@ActiveProfiles("test")
@Import({TestContainerConfig.class, AuthIntegrationTest.Routes.class})
class AuthIntegrationTest {

    private static final String EMAIL = "admin@example.org";
    private static final String PDF = "%PDF-1.7\n%%EOF";

    @TempDir
    static Path temp;
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @DynamicPropertySource
    static void bootstrapCredentials(DynamicPropertyRegistry registry) {
        registry.add("studio.bootstrap.email", () -> "  ADMIN@EXAMPLE.ORG  ");
        registry.add("studio.bootstrap.password", () -> PASSWORD);
        registry.add("studio.storage.local-directory", () -> storageDirectory().toString());
    }

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private AdminBootstrap bootstrap;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private LoadingCache<String, Bucket> loginBuckets;
    @Autowired
    private SessionRepository<?> sessions;
    @Autowired
    private MediaAssetRepo assets;
    @Autowired
    private ResumeService resumeService;

    private String cookie;
    private String token;

    @BeforeEach
    void reset() throws IOException {
        assertEquals("portfolio_test", jdbc.queryForObject("SELECT current_database()", String.class));
        jdbc.update("DELETE FROM spring_session");
        assertEquals(1, jdbc.update("UPDATE admins SET enabled = TRUE WHERE email = ?", EMAIL));
        loginBuckets.invalidateAll();
        for (String table : List.of("project_technology", "projects", "technologies", "technology_categories",
                "social_links", "profiles", "certifications", "resumes", "education", "experiences")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("DELETE FROM media_deletions");
        jdbc.update("DELETE FROM media_assets");
        try (var files = Files.list(storageDirectory())) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
    }

    @Test
    void bootstrapHashesOnceAndNeverReenablesAnExistingAdmin() {
        String hash = jdbc.queryForObject("SELECT password_hash FROM admins", String.class);
        assertTrue(encoder.matches(PASSWORD, hash));
        jdbc.update("UPDATE admins SET enabled = FALSE");
        bootstrap.run(null);
        assertEquals(hash, jdbc.queryForObject("SELECT password_hash FROM admins", String.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM admins WHERE enabled", Integer.class));
    }

    @Test
    void loginRotatesSessionAndCsrfAndLogoutRevokesAccess() throws Exception {
        refreshCsrf();
        String initial = cookie;
        var login = login("  ADMIN@EXAMPLE.ORG ", PASSWORD);
        assertEquals(200, login.statusCode(), login.body());
        cookie = sessionCookie(login);
        assertNotEquals(initial, cookie);
        assertEquals(Map.of("email", EMAIL, "role", "ADMIN"), mapper.readValue(login.body(), Map.class));
        assertEquals(1800, jdbc.queryForObject(
                "SELECT max_inactive_interval FROM spring_session WHERE principal_name = ?", Integer.class, EMAIL));

        for (byte[] value : jdbc.queryForList("SELECT attribute_bytes FROM spring_session_attributes", byte[].class)) {
            String attribute = new String(value, StandardCharsets.ISO_8859_1);
            assertFalse(attribute.contains(PASSWORD));
            assertFalse(attribute.contains(jdbc.queryForObject("SELECT password_hash FROM admins", String.class)));
        }

        var me = get(AUTH + "/me");
        assertEquals(200, me.statusCode(), me.body());
        assertEquals(mapper.readTree(login.body()), mapper.readTree(me.body()));
        assertError(send(request(AUTH + "/me").header("Cookie", initial)), 401, "UNAUTHORIZED");
        assertError(post(AUTH + "/logout", ""), 403, "FORBIDDEN");
        refreshCsrf();
        assertEquals(201, post(PROJECT, "{\"title\":\"Demo\",\"slug\":\"demo\"}").statusCode());
        var logout = post(AUTH + "/logout", "");
        assertEquals(204, logout.statusCode(), logout.body());
        assertTrue(logout.headers().firstValue("Set-Cookie").orElseThrow().contains("Max-Age=0"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name IS NOT NULL",
                Integer.class));
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
    }

    @Test
    void missingOrInvalidCsrfCannotLogIn() throws Exception {
        assertError(login(EMAIL, PASSWORD), 403, "FORBIDDEN");
        refreshCsrf();
        token = "invalid";
        assertError(login(EMAIL, PASSWORD), 403, "FORBIDDEN");
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
    }

    @Test
    void invalidUnknownAndDisabledAccountsLookTheSame() throws Exception {
        refreshCsrf();
        assertError(login(EMAIL, "wrong"), 401, "INVALID_CREDENTIALS");
        assertError(login("unknown@example.org", PASSWORD), 401, "INVALID_CREDENTIALS");
        jdbc.update("UPDATE admins SET enabled = FALSE");
        assertError(login(EMAIL, PASSWORD), 401, "INVALID_CREDENTIALS");
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
    }

    @Test
    void validationDoesNotEchoPasswords() throws Exception {
        refreshCsrf();
        assertError(login("invalid", PASSWORD), 400, "VALIDATION_FAILED");
        assertError(login(EMAIL, "é".repeat(37)), 401, "INVALID_CREDENTIALS");
        assertError(post(AUTH + "/login", "{"), 400, "MALFORMED_JSON");
    }

    @Test
    void signedInUserWithoutAdminRoleCannotReadOrWrite() throws Exception {
        signIn();
        refreshCsrf();
        replaceRole(sessions);
        assertError(get(AUTH + "/me"), 403, "FORBIDDEN");
        assertError(get(MEDIA + "/storage/check"), 403, "FORBIDDEN");
        assertError(get(MEDIA), 403, "FORBIDDEN");
        assertError(get(MEDIA + "/1"), 403, "FORBIDDEN");
        assertError(get(MEDIA + "/1/download"), 403, "FORBIDDEN");
        assertError(post(PROJECT, "{}"), 403, "FORBIDDEN");
        assertError(multipart(PDF), 403, "FORBIDDEN");
        assertNoMedia();
    }

    @Test
    void multipartValidationAndServletLimitsUseStandardErrors() throws Exception {
        signIn();
        refreshCsrf();
        assertError(multipart(null), 400, "MISSING_PART");
        assertError(multipart("<html>wrong format</html>"), 400, "INVALID_FILE");
        assertError(multipart("%PDF-1.7\n" + "x".repeat(1024)), 413, "FILE_TOO_LARGE");
        assertError(multipart("%PDF-1.7\n" + "x".repeat(2048)), 413, "FILE_TOO_LARGE");
        assertNoMedia();
    }

    @Test
    void storageCheckRequiresAdminAndReportsActiveProvider() throws Exception {
        assertError(get(MEDIA + "/storage/check"), 401, "UNAUTHORIZED");
        signIn();
        var result = get(MEDIA + "/storage/check");
        assertEquals(200, result.statusCode(), result.body());
        assertEquals("local", mapper.readTree(result.body()).get("provider").asString());
        assertTrue(mapper.readTree(result.body()).get("connected").asBoolean());
        assertEquals(200, get("/actuator/health").statusCode());
    }

    @Test
    void uploadRequiresAuthenticatedAdminAndFreshCsrf() throws Exception {
        refreshCsrf();
        assertError(multipart(PDF), 401, "UNAUTHORIZED");
        signIn();
        // Login replaced the pre-authentication CSRF token.
        assertError(multipart(PDF), 403, "FORBIDDEN");
        assertNoMedia();
    }

    @Test
    void uploadStoresBytesAndCommitsPrivateMetadataWithUniqueKeys() throws Exception {
        signIn();
        refreshCsrf();
        long first = assertSuccessfulUpload(multipart(PDF));
        long second = assertSuccessfulUpload(multipart(PDF));
        assertNotEquals(first, second);

        String firstKey = jdbc.queryForObject("SELECT object_key FROM media_assets WHERE id = ?", String.class, first);
        String secondKey = jdbc.queryForObject("SELECT object_key FROM media_assets WHERE id = ?", String.class, second);
        assertNotEquals(firstKey, secondKey);
        assertEquals(2, assets.count());

        // A late failure transition must not invalidate a completed upload.
        assertEquals(0, assets.transition(first, MediaStatus.PENDING, MediaStatus.FAILED, Instant.now()));
        assertEquals(MediaStatus.READY, assets.findById(first).orElseThrow().getStatus());
        try (var files = Files.list(storageDirectory())) {
            assertEquals(2, files.count());
        }
    }

    @Test
    void storageFailureLeavesOnlyFailedPrivateMetadata() throws Exception {
        signIn();
        refreshCsrf();
        Path directory = storageDirectory();
        Files.delete(directory);
        Files.writeString(directory, "test-only storage fault");
        try {
            assertError(multipart(PDF), 503, "STORAGE_UNAVAILABLE");
            var failed = assets.findAll();
            assertEquals(1, failed.size());
            assertEquals(MediaStatus.FAILED, failed.getFirst().getStatus());
            assertEquals("PRIVATE", failed.getFirst().getVisibility().name());
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM media_assets WHERE status = 'READY'", Integer.class));
            assertDoesNotThrow(() -> UUID.fromString(failed.getFirst().getObjectKey()));
        } finally {
            Files.delete(directory);
            Files.createDirectory(directory);
        }
    }

    @Test
    void mediaReadApisRequireAdminAndExposeOnlyMetadata() throws Exception {
        assertError(get(MEDIA), 401, "UNAUTHORIZED");
        assertError(get(MEDIA + "/1"), 401, "UNAUTHORIZED");
        assertError(get(MEDIA + "/1/download"), 401, "UNAUTHORIZED");

        signIn();
        var empty = get(MEDIA);
        assertEquals(200, empty.statusCode(), empty.body());
        var emptyPage = mapper.readTree(empty.body());
        assertTrue(emptyPage.get("items").isEmpty());
        assertEquals(0, emptyPage.get("page").asInt());
        assertEquals(20, emptyPage.get("size").asInt());
        assertEquals(0, emptyPage.get("totalElements").asInt());

        refreshCsrf();
        long first = assertSuccessfulUpload(multipart(PDF));
        long second = assertSuccessfulUpload(multipart(PDF));
        jdbc.update("UPDATE media_assets SET status = 'FAILED' WHERE id = ?", first);

        var firstPage = get(MEDIA + "?page=0&size=1");
        assertEquals(200, firstPage.statusCode(), firstPage.body());
        assertTrue(firstPage.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        var page = mapper.readTree(firstPage.body());
        assertEquals(0, page.get("page").asInt());
        assertEquals(1, page.get("size").asInt());
        assertEquals(2, page.get("totalElements").asInt());
        assertEquals(2, page.get("totalPages").asInt());
        assertEquals(1, page.get("items").size());
        assertEquals(second, page.get("items").get(0).get("id").asLong());
        assertTrue(page.get("items").get(0).path("objectKey").isMissingNode());
        assertFalse(firstPage.body().contains(assets.findById(second).orElseThrow().getObjectKey()));

        var secondPage = get(MEDIA + "?page=1&size=1");
        assertEquals(200, secondPage.statusCode(), secondPage.body());
        var item = mapper.readTree(secondPage.body()).get("items").get(0);
        assertEquals(first, item.get("id").asLong());
        assertEquals("FAILED", item.get("status").asString());
        var detail = get(MEDIA + "/" + first);
        assertEquals(200, detail.statusCode(), detail.body());
        assertEquals(item, mapper.readTree(detail.body()));
        assertTrue(detail.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        assertFalse(detail.body().contains(assets.findById(first).orElseThrow().getObjectKey()));
        assertError(get(MEDIA + "/" + Long.MAX_VALUE), 404, "NOT_FOUND");

        for (String query : List.of("?page=-1", "?size=0", "?size=101", "?page=2147483647&size=100")) {
            assertError(get(MEDIA + query), 400, "BAD_REQUEST");
        }
        assertError(get(MEDIA + "?page=invalid"), 400, "TYPE_MISMATCH");
    }

    @Test
    void onlyReadyMediaCanBeDownloadedByAdmin() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        String path = MEDIA + "/" + id + "/download";
        assertFile(getBytes(path, true), PDF.getBytes(StandardCharsets.UTF_8), "application/pdf",
                "resume.pdf", "attachment");
        assertError(send(request(path)), 401, "UNAUTHORIZED");

        for (String state : List.of("PENDING", "FAILED")) {
            jdbc.update("UPDATE media_assets SET status = ? WHERE id = ?", state, id);
            assertError(get(path), 409, "CONFLICT");
        }
        assertError(get(MEDIA + "/" + Long.MAX_VALUE + "/download"), 404, "NOT_FOUND");
    }

    @Test
    void publicAccessRequiresReadyMediaAndAnEligibleReferenceNotAVisibilityFlag() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        String path = PUBLIC_MEDIA + "/" + id;
        String legacy = LEGACY_PUBLIC_MEDIA + "/" + id;
        assertError(send(request(path)), 404, "NOT_FOUND");
        assertError(get(path), 404, "NOT_FOUND");

        // Legacy metadata is insufficient to authorize a download.
        jdbc.update("UPDATE media_assets SET visibility = 'PUBLIC' WHERE id = ?", id);
        assertError(send(request(path)), 404, "NOT_FOUND");
        assertError(send(request(legacy)), 404, "NOT_FOUND");
        jdbc.update("UPDATE media_assets SET visibility = 'PRIVATE' WHERE id = ?", id);
        long resume = create(RESUME, Map.of("title", "Resume", "documentId", id));
        assertError(send(request(path)), 404, "NOT_FOUND");
        publication(RESUME + "/" + resume + "/activate");
        assertPublicPdf(id);
        assertFile(getBytes(legacy, false), PDF.getBytes(StandardCharsets.UTF_8),
                "application/pdf", "resume.pdf", "attachment");
        assertEquals(MediaVisibility.PRIVATE, assets.findById(id).orElseThrow().getVisibility());
        for (String state : List.of("PENDING", "FAILED")) {
            jdbc.update("UPDATE media_assets SET status = ? WHERE id = ?", state, id);
            assertError(send(request(path)), 404, "NOT_FOUND");
            assertError(send(request(legacy)), 404, "NOT_FOUND");
        }
        jdbc.update("UPDATE media_assets SET status = 'READY' WHERE id = ?", id);
        assertPublicPdf(id);
        publication(RESUME + "/" + resume + "/deactivate");
        assertError(send(request(path)), 404, "NOT_FOUND");
        assertError(send(request(legacy)), 404, "NOT_FOUND");
        assertError(send(request(PUBLIC_MEDIA + "/" + Long.MAX_VALUE)), 404, "NOT_FOUND");
    }

    @Test
    void publicImageIsDisplayedInlineWithItsVerifiedContentType() throws Exception {
        signIn();
        refreshCsrf();
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a6xoAAAAASUVORK5CYII=");
        var upload = multipart("portrait.png", "image/png", png);
        assertEquals(201, upload.statusCode(), upload.body());
        long id = mapper.readTree(upload.body()).get("id").asLong();
        create(PROFILE, Map.of("fullName", "Public profile", "imageId", id));
        assertFile(getBytes(PUBLIC_MEDIA + "/" + id, false), png, "image/png", "portrait.png", "inline");
        assertEquals(MediaVisibility.PRIVATE, assets.findById(id).orElseThrow().getVisibility());
        assertFile(getBytes(MEDIA + "/" + id + "/download", true), png, "image/png", "portrait.png", "attachment");
    }

    @Test
    void missingOrCorruptBlobReturnsJsonWithoutBinaryHeaders() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        String path = MEDIA + "/" + id + "/download";
        var blob = storageDirectory().resolve(assets.findById(id).orElseThrow().getObjectKey());
        for (String content : List.of(PDF + "x", PDF.substring(0, 9), "x".repeat(PDF.length()))) {
            Files.writeString(blob, content);
            var result = get(path);
            assertError(result, 502, "STORAGE_INVALID_RESPONSE");
            assertTrue(result.headers().firstValue("Content-Disposition").isEmpty());
            assertTrue(result.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        }
        Files.delete(blob);
        var missing = get(path);
        assertError(missing, 404, "NOT_FOUND");
        assertTrue(missing.headers().firstValue("Content-Disposition").isEmpty());
    }

    @Test
    void deletionAndCleanupRequireAnEnabledAdminAndCsrf() throws Exception {
        refreshCsrf();
        assertError(delete(MEDIA + "/1"), 401, "UNAUTHORIZED");
        assertError(post(MEDIA + "/cleanup", ""), 401, "UNAUTHORIZED");

        signIn();
        assertError(delete(MEDIA + "/1"), 403, "FORBIDDEN");
        assertError(post(MEDIA + "/cleanup", ""), 403, "FORBIDDEN");

        refreshCsrf();
        replaceRole(sessions);
        assertError(delete(MEDIA + "/1"), 403, "FORBIDDEN");
        assertError(post(MEDIA + "/cleanup", ""), 403, "FORBIDDEN");
    }

    @Test
    void unreferencedMediaIsRemovedAndRepeatDeleteSucceeds() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        String key = assets.findById(id).orElseThrow().getObjectKey();
        Path blob = storageDirectory().resolve(key);
        jdbc.update("UPDATE media_assets SET visibility = 'PUBLIC' WHERE id = ?", id);

        assertEquals(204, delete(MEDIA + "/" + id).statusCode());
        assertTrue(assets.findById(id).isEmpty());
        assertFalse(Files.exists(blob));
        assertEquals(0, queued());
        assertError(get(MEDIA + "/" + id), 404, "NOT_FOUND");
        assertError(send(request(PUBLIC_MEDIA + "/" + id)), 404, "NOT_FOUND");

        assertEquals(204, delete(MEDIA + "/" + id).statusCode());
        assertEquals(204, delete(MEDIA + "/" + Long.MAX_VALUE).statusCode());
        assertError(delete(MEDIA + "/0"), 400, "BAD_REQUEST");
    }

    @Test
    void referencesInAnyPortfolioTableBlockDeletionBeforeStorageChanges() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        Path blob = storageDirectory().resolve(assets.findById(id).orElseThrow().getObjectKey());

        var references = List.of(
                Map.entry("INSERT INTO projects (title, slug, status, image_id) VALUES ('Demo', 'media-reference', 'DRAFT', ?)",
                        "DELETE FROM projects WHERE image_id = ?"),
                Map.entry("INSERT INTO certifications (name, issuer, document_id) VALUES ('Demo', 'Demo', ?)",
                        "DELETE FROM certifications WHERE document_id = ?"),
                Map.entry("INSERT INTO profiles (full_name, image_id) VALUES ('Demo', ?)",
                        "DELETE FROM profiles WHERE image_id = ?"),
                Map.entry("INSERT INTO resumes (title, document_id) VALUES ('Demo', ?)",
                        "DELETE FROM resumes WHERE document_id = ?")
        );

        for (var reference : references) {
            jdbc.update(reference.getKey(), id);
            try {
                assertError(delete(MEDIA + "/" + id), 409, "CONFLICT");
                assertEquals(MediaStatus.READY, assets.findById(id).orElseThrow().getStatus());
                assertArrayEquals(PDF.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(blob));
                assertEquals(0, queued());
            } finally {
                jdbc.update(reference.getValue(), id);
            }
        }
        assertEquals(204, delete(MEDIA + "/" + id).statusCode());
        assertFalse(Files.exists(blob));
    }

    @Test
    void pendingAndRecentlyFailedUploadsAreProtected() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        Path blob = storageDirectory().resolve(assets.findById(id).orElseThrow().getObjectKey());

        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", id);
        assertError(delete(MEDIA + "/" + id), 409, "CONFLICT");
        jdbc.update("UPDATE media_assets SET status = 'FAILED', updated_at = CURRENT_TIMESTAMP WHERE id = ?", id);
        assertError(delete(MEDIA + "/" + id), 409, "CONFLICT");
        assertEquals(0, mapper.readTree(post(MEDIA + "/cleanup", "").body()).get("attempted").asInt());
        assertTrue(Files.exists(blob));
        assertEquals(0, queued());

        ageFailed(id);
        // An earlier failed upload may have no object at all.
        Files.delete(blob);
        assertEquals(204, delete(MEDIA + "/" + id).statusCode());
        assertEquals(0, assets.count());
        assertEquals(0, queued());
    }

    @Test
    void failedStorageDeletionKeepsRetryRecordAndRevokesAccess() throws Exception {
        signIn();
        refreshCsrf();
        long id = assertSuccessfulUpload(multipart(PDF));
        String key = assets.findById(id).orElseThrow().getObjectKey();
        String path = MEDIA + "/" + id;
        jdbc.update("UPDATE media_assets SET visibility = 'PUBLIC' WHERE id = ?", id);

        Path dir = storageDirectory();
        Path parked = dir.resolveSibling("media-parked");
        Files.move(dir, parked);
        Files.writeString(dir, "test storage failure");
        try {
            assertError(delete(path), 503, "STORAGE_UNAVAILABLE");
            assertFalse(assets.existsById(id));
            assertEquals(1, queued());
            assertEquals(key, jdbc.queryForObject("SELECT object_key FROM media_deletions WHERE id = ?", String.class, id));
            assertError(send(request(PUBLIC_MEDIA + "/" + id)), 404, "NOT_FOUND");
            assertError(get(path), 404, "NOT_FOUND");
            var failure = post(MEDIA + "/cleanup", "");
            assertEquals(200, failure.statusCode(), failure.body());
            var report = mapper.readTree(failure.body());
            assertEquals(1, report.get("failed").asInt());
            assertEquals("STORAGE_UNAVAILABLE", report.get("items").get(0).get("errorCode").asString());
            assertFalse(failure.body().contains(key));
        } finally {
            Files.delete(dir);
            Files.move(parked, dir);
        }

        var retry = post(MEDIA + "/cleanup", "");
        assertEquals(200, retry.statusCode(), retry.body());
        assertEquals(1, mapper.readTree(retry.body()).get("deleted").asInt());
        assertEquals(0, queued());
        assertFalse(Files.exists(dir.resolve(key)));
    }

    @Test
    void cleanupIsBoundedAndOnlyDeletesEligibleFailedUploads() throws Exception {
        signIn();
        refreshCsrf();
        long first = assertSuccessfulUpload(multipart(PDF));
        long second = assertSuccessfulUpload(multipart(PDF));
        long ready = assertSuccessfulUpload(multipart(PDF));
        long pending = assertSuccessfulUpload(multipart(PDF));
        ageFailed(first);
        ageFailed(second);
        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", pending);

        assertError(post(MEDIA + "/cleanup?limit=0", ""), 400, "BAD_REQUEST");
        assertError(post(MEDIA + "/cleanup?limit=21", ""), 400, "BAD_REQUEST");

        var result = post(MEDIA + "/cleanup?limit=1", "");
        assertEquals(200, result.statusCode(), result.body());
        var report = mapper.readTree(result.body());
        assertEquals(1, report.get("attempted").asInt());
        assertEquals(1, report.get("deleted").asInt());
        assertEquals(0, report.get("failed").asInt());
        assertEquals(first, report.get("items").get(0).get("id").asLong());
        assertFalse(assets.existsById(first));
        assertTrue(assets.existsById(second));

        assertEquals(1, mapper.readTree(post(MEDIA + "/cleanup", "").body()).get("deleted").asInt());
        assertFalse(assets.existsById(second));
        assertTrue(assets.existsById(ready));
        assertTrue(assets.existsById(pending));
        assertEquals(0, queued());
        assertEquals(0, mapper.readTree(post(MEDIA + "/cleanup", "").body()).get("attempted").asInt());
    }

    private void ageFailed(long id) {
        jdbc.update("UPDATE media_assets SET status = 'FAILED', updated_at = CURRENT_TIMESTAMP - INTERVAL '2 hours' WHERE id = ?", id);
    }

    private int queued() {
        return jdbc.queryForObject("SELECT count(*) FROM media_deletions", Integer.class);
    }

    private HttpResponse<String> delete(String path) throws Exception {
        var request = request(path);
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        if (token != null) {
            request.header("X-CSRF-TOKEN", token);
        }
        return send(request.DELETE());
    }

    @Test
    void contentRoutesRequireAdminAndCsrf() throws Exception {
        var paths = List.of(TECHNOLOGY_CATEGORY, TECHNOLOGY, PROJECT, CERTIFICATION,
                EDUCATION, EXPERIENCE, PROFILE, SOCIAL_LINK, RESUME);
        refreshCsrf();
        for (String path : paths) {
            assertError(get(path), 401, "UNAUTHORIZED");
            assertError(post(path, "{}"), 401, "UNAUTHORIZED");
        }
        signIn();
        for (String path : paths) {
            assertError(post(path, "{}"), 403, "FORBIDDEN");
            assertError(put(path + "/1", "{}"), 403, "FORBIDDEN");
            assertError(delete(path + "/1"), 403, "FORBIDDEN");
        }
        refreshCsrf();
        replaceRole(sessions);
        for (String path : paths) {
            assertError(get(path), 403, "FORBIDDEN");
            assertError(post(path, "{}"), 403, "FORBIDDEN");
        }
    }

    @Test
    void publishingRoutesRequireAdminAndCsrf() throws Exception {
        var paths = List.of(PROJECT + "/1/publish", PROJECT + "/1/unpublish",
                RESUME + "/1/activate", RESUME + "/1/deactivate");
        refreshCsrf();
        for (String path : paths) {
            assertError(post(path, ""), 401, "UNAUTHORIZED");
        }
        signIn();
        for (String path : paths) {
            assertError(post(path, ""), 403, "FORBIDDEN");
        }
        refreshCsrf();
        replaceRole(sessions);
        for (String path : paths) {
            assertError(post(path, ""), 403, "FORBIDDEN");
        }
    }

    @Test
    void projectPublishingValidatesReadyMediaAndDoesNotMakeStoragePublic() throws Exception {
        signIn();
        refreshCsrf();
        long image = uploadImage();
        var request = Map.<String, Object>of("title", "Publish demo", "slug", "publish-demo", "imageId", image);
        long id = create(PROJECT, request);
        String path = PROJECT + "/" + id;

        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", image);
        assertError(post(path + "/publish", ""), 409, "CONFLICT");
        assertEquals("DRAFT", read(path).get("status").asString());
        jdbc.update("UPDATE media_assets SET status = 'READY' WHERE id = ?", image);

        assertEquals("PUBLISHED", publication(path + "/publish").get("status").asString());
        assertEquals("PUBLISHED", publication(path + "/publish").get("status").asString());
        assertError(put(path, mapper.writeValueAsString(request)), 409, "CONFLICT");
        assertError(delete(path), 409, "CONFLICT");
        assertEquals("PRIVATE", assets.findById(image).orElseThrow().getVisibility().name());
        assertPublicImage(image);
        assertEquals("DRAFT", publication(path + "/unpublish").get("status").asString());
        assertError(send(request(PUBLIC_MEDIA + "/" + image)), 404, "NOT_FOUND");
        assertEquals("DRAFT", publication(path + "/unpublish").get("status").asString());
        change(PROJECT, id, request);
        assertError(post(PROJECT + "/" + Long.MAX_VALUE + "/publish", ""), 404, "NOT_FOUND");
    }

    @Test
    void resumeActivationSwitchesAtomicallyAndPreservesPreviousOnValidationFailure() throws Exception {
        signIn();
        refreshCsrf();
        long firstPdf = assertSuccessfulUpload(multipart(PDF));
        long secondPdf = assertSuccessfulUpload(multipart(PDF));
        long first = create(RESUME, Map.of("title", "First resume", "documentId", firstPdf));
        long second = create(RESUME, Map.of("title", "Second resume", "documentId", secondPdf));

        assertTrue(publication(RESUME + "/" + first + "/activate").get("active").asBoolean());
        assertTrue(publication(RESUME + "/" + first + "/activate").get("active").asBoolean());
        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", secondPdf);
        assertError(post(RESUME + "/" + second + "/activate", ""), 409, "CONFLICT");
        assertTrue(read(RESUME + "/" + first).get("active").asBoolean());
        assertFalse(read(RESUME + "/" + second).get("active").asBoolean());
        jdbc.update("UPDATE media_assets SET status = 'READY' WHERE id = ?", secondPdf);
        assertTrue(publication(RESUME + "/" + second + "/activate").get("active").asBoolean());
        assertFalse(read(RESUME + "/" + first).get("active").asBoolean());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM resumes WHERE active", Integer.class));
        assertError(delete(RESUME + "/" + second), 409, "CONFLICT");
        change(RESUME, first, Map.of("title", "Archived resume", "documentId", firstPdf));
        assertEquals("PRIVATE", assets.findById(secondPdf).orElseThrow().getVisibility().name());
        assertPublicPdf(secondPdf);
        assertError(send(request(PUBLIC_MEDIA + "/" + firstPdf)), 404, "NOT_FOUND");
        assertFalse(publication(RESUME + "/" + second + "/deactivate").get("active").asBoolean());
        assertError(send(request(PUBLIC_MEDIA + "/" + secondPdf)), 404, "NOT_FOUND");
        assertFalse(publication(RESUME + "/" + second + "/deactivate").get("active").asBoolean());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM resumes WHERE active", Integer.class));
        assertError(post(RESUME + "/" + Long.MAX_VALUE + "/activate", ""), 404, "NOT_FOUND");
    }

    @Test
    void concurrentResumeActivationsLeaveExactlyOneActiveVersion() throws Exception {
        signIn();
        refreshCsrf();
        long pdf = assertSuccessfulUpload(multipart(PDF));
        long first = create(RESUME, Map.of("title", "First", "documentId", pdf));
        long second = create(RESUME, Map.of("title", "Second", "documentId", pdf));
        var a = CompletableFuture.supplyAsync(() -> resumeService.activate(first));
        var b = CompletableFuture.supplyAsync(() -> resumeService.activate(second));
        CompletableFuture.allOf(a, b).get(20, TimeUnit.SECONDS);
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM resumes WHERE active", Integer.class));
    }

    private JsonNode publication(String path) throws Exception {
        var result = post(path, "");
        assertEquals(200, result.statusCode(), result.body());
        assertTrue(result.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        return mapper.readTree(result.body());
    }

    @Test
    void publicPortfolioAllowsOnlyExplicitReadsAndHandlesEmptyContent() throws Exception {
        for (String path : List.of("/projects", "/technologies", "/certifications", "/experiences", "/education")) {
            assertTrue(publicRead(path).isArray());
            assertTrue(publicRead(path).isEmpty());
        }
        for (String path : List.of("/profile", "/resume", "/projects/missing")) {
            assertError(send(request(PUBLIC_API + path)), 404, "NOT_FOUND");
        }
        assertError(get(PUBLIC_API + "/projects/missing/preview"), 401, "UNAUTHORIZED");
        assertError(get(PUBLIC_API + "/media"), 401, "UNAUTHORIZED");
        assertError(get(LEGACY_PUBLIC_MEDIA), 401, "UNAUTHORIZED");
        assertError(get(PROJECT), 401, "UNAUTHORIZED");
        refreshCsrf();
        assertError(post(PUBLIC_API + "/projects", "{}"), 401, "UNAUTHORIZED");
        assertError(post(PUBLIC_MEDIA + "/1", "{}"), 401, "UNAUTHORIZED");
        signIn();
        refreshCsrf();
        assertError(post(PUBLIC_API + "/projects", "{}"), 403, "FORBIDDEN");
        assertError(put(PUBLIC_API + "/profile", "{}"), 403, "FORBIDDEN");
        assertError(delete(PUBLIC_API + "/resume"), 403, "FORBIDDEN");
        assertError(delete(PUBLIC_MEDIA + "/1"), 403, "FORBIDDEN");
        assertError(delete(LEGACY_PUBLIC_MEDIA + "/1"), 403, "FORBIDDEN");
    }

    @Test
    void publicProjectsAndResumeReflectPublishingAndRevokeFileAccess() throws Exception {
        signIn();
        refreshCsrf();
        long category = create(TECHNOLOGY_CATEGORY, Map.of("name", "Backend"));
        long java = create(TECHNOLOGY, Map.of("name", "Java", "categoryId", category, "displayOrder", 2));
        long spring = create(TECHNOLOGY, Map.of("name", "Spring", "categoryId", category, "displayOrder", 1));
        long image = uploadImage();
        long first = create(PROJECT, Map.of("title", "First project", "slug", "first-project", "displayOrder", 2,
                "imageId", image, "technologyIds", List.of(java, spring)));
        long second = create(PROJECT, Map.of("title", "Second project", "slug", "second-project", "displayOrder", 1));
        create(PROJECT, Map.of("title", "Private draft", "slug", "private-draft"));
        assertTrue(publicRead("/projects").isEmpty());
        publication(PROJECT + "/" + first + "/publish");
        publication(PROJECT + "/" + second + "/publish");

        var list = publicRead("/projects");
        assertEquals(2, list.size());
        assertEquals("second-project", list.get(0).get("slug").asString());
        assertEquals("first-project", list.get(1).get("slug").asString());
        var detail = publicRead("/projects/first-project");
        assertEquals(list.get(1), detail);
        assertEquals(image, detail.get("imageId").asLong());
        assertEquals(spring, detail.get("technologies").get(0).get("id").asLong());
        assertEquals(java, detail.get("technologies").get(1).get("id").asLong());
        assertFalse(detail.has("status"));
        assertFalse(detail.has("createdAt"));
        assertFalse(detail.has("updatedAt"));
        assertFalse(detail.has("objectKey"));
        assertError(send(request(PUBLIC_API + "/projects/private-draft")), 404, "NOT_FOUND");
        assertPublicImage(image);

        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", image);
        assertTrue(publicRead("/projects/first-project").get("imageId").isNull());
        assertError(send(request(PUBLIC_MEDIA + "/" + image)), 404, "NOT_FOUND");
        jdbc.update("UPDATE media_assets SET status = 'READY' WHERE id = ?", image);
        publication(PROJECT + "/" + first + "/unpublish");
        assertEquals(1, publicRead("/projects").size());
        assertError(send(request(PUBLIC_API + "/projects/first-project")), 404, "NOT_FOUND");
        assertError(send(request(PUBLIC_MEDIA + "/" + image)), 404, "NOT_FOUND");

        long pdf1 = assertSuccessfulUpload(multipart(PDF));
        long pdf2 = assertSuccessfulUpload(multipart(PDF));
        long resume1 = create(RESUME, Map.of("title", "First resume", "documentId", pdf1));
        long resume2 = create(RESUME, Map.of("title", "Second resume", "documentId", pdf2));
        assertError(send(request(PUBLIC_API + "/resume")), 404, "NOT_FOUND");
        publication(RESUME + "/" + resume1 + "/activate");
        assertEquals(pdf1, publicRead("/resume").get("documentId").asLong());
        assertPublicPdf(pdf1);
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf2)), 404, "NOT_FOUND");
        publication(RESUME + "/" + resume2 + "/activate");
        var resume = publicRead("/resume");
        assertEquals("Second resume", resume.get("title").asString());
        assertEquals(pdf2, resume.get("documentId").asLong());
        assertFalse(resume.has("active"));
        assertFalse(resume.has("createdAt"));
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf1)), 404, "NOT_FOUND");
        assertPublicPdf(pdf2);
        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", pdf2);
        assertError(send(request(PUBLIC_API + "/resume")), 404, "NOT_FOUND");
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf2)), 404, "NOT_FOUND");
        publication(RESUME + "/" + resume2 + "/deactivate");
        assertError(send(request(PUBLIC_API + "/resume")), 404, "NOT_FOUND");
    }

    @Test
    void publicContentUsesSafeFieldsAndDeterministicOrdering() throws Exception {
        signIn();
        refreshCsrf();
        long portrait = uploadImage();
        long older = create(PROFILE, Map.of("fullName", "Previous profile", "email", "old@example.org"));
        long latest = create(PROFILE, Map.of("fullName", "Portfolio owner", "bio", "Backend engineer",
                "email", "private@example.org", "imageId", portrait, "location", "Chennai"));
        create(SOCIAL_LINK, Map.of("profileId", older, "platform", "Old link", "url", "https://example.org/old"));
        create(SOCIAL_LINK, Map.of("profileId", latest, "platform", "GitHub", "url", "https://github.com/example", "displayOrder", 2));
        create(SOCIAL_LINK, Map.of("profileId", latest, "platform", "LinkedIn", "url", "https://linkedin.com/in/example", "displayOrder", 1));
        var profile = publicRead("/profile");
        assertEquals("Portfolio owner", profile.get("fullName").asString());
        assertEquals(portrait, profile.get("imageId").asLong());
        assertEquals("Chennai", profile.get("location").asString());
        assertFalse(profile.has("email"));
        assertFalse(profile.has("id"));
        assertFalse(profile.has("createdAt"));
        assertEquals(2, profile.get("socialLinks").size());
        assertEquals("LinkedIn", profile.get("socialLinks").get(0).get("platform").asString());
        assertFalse(profile.get("socialLinks").get(0).has("profileId"));
        assertFalse(profile.toString().contains("private@example.org"));
        assertPublicImage(portrait);

        long backend = create(TECHNOLOGY_CATEGORY, Map.of("name", "Backend", "displayOrder", 2));
        create(TECHNOLOGY_CATEGORY, Map.of("name", "Frontend", "displayOrder", 1));
        create(TECHNOLOGY, Map.of("categoryId", backend, "name", "Java", "displayOrder", 2));
        create(TECHNOLOGY, Map.of("categoryId", backend, "name", "Spring", "iconKey", "spring", "displayOrder", 1));
        var stack = publicRead("/technologies");
        assertEquals("Frontend", stack.get(0).get("name").asString());
        assertTrue(stack.get(0).get("technologies").isEmpty());
        assertEquals("Backend", stack.get(1).get("name").asString());
        assertEquals("Spring", stack.get(1).get("technologies").get(0).get("name").asString());
        assertEquals("spring", stack.get(1).get("technologies").get(0).get("iconKey").asString());

        long pdf = assertSuccessfulUpload(multipart(PDF));
        create(CERTIFICATION, Map.of("name", "Undated", "issuer", "Example"));
        create(CERTIFICATION, Map.of("name", "Recent", "issuer", "Example", "issuedDate", "2026-01-01",
                "credentialId", "private-id", "credentialUrl", "https://example.org/verify", "documentId", pdf));
        var certificates = publicRead("/certifications");
        assertEquals("Recent", certificates.get(0).get("name").asString());
        assertEquals("2026-01-01", certificates.get(0).get("issuedDate").asString());
        assertEquals(pdf, certificates.get(0).get("documentId").asLong());
        assertFalse(certificates.get(0).has("credentialId"));
        assertEquals("Undated", certificates.get(1).get("name").asString());
        assertPublicPdf(pdf);
        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", pdf);
        assertTrue(publicRead("/certifications").get(0).get("documentId").isNull());
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf)), 404, "NOT_FOUND");

        create(EXPERIENCE, Map.of("company", "Past", "designation", "Intern", "startDate", "2025-06-01",
                "endDate", "2025-07-01"));
        create(EXPERIENCE, Map.of("company", "Current", "designation", "Engineer", "currentJob", true));
        var experience = publicRead("/experiences");
        assertEquals("Current", experience.get(0).get("company").asString());
        assertTrue(experience.get(0).get("currentJob").asBoolean());
        assertEquals("Past", experience.get(1).get("company").asString());
        create(EDUCATION, Map.of("institution", "School", "degree", "Higher Secondary", "startDate", "2019-06-01"));
        create(EDUCATION, Map.of("institution", "College", "degree", "B.E.", "startDate", "2021-06-01"));
        var degrees = publicRead("/education");
        assertEquals("College", degrees.get(0).get("institution").asString());
        assertEquals("School", degrees.get(1).get("institution").asString());
    }

    @Test
    void sharedMediaRemainsAvailableOnlyWhileAtLeastOnePublishedReferenceExists() throws Exception {
        signIn();
        refreshCsrf();
        long image = uploadImage();
        long first = create(PROJECT, Map.of("title", "First", "slug", "first", "imageId", image));
        long second = create(PROJECT, Map.of("title", "Second", "slug", "second", "imageId", image));
        String path = PUBLIC_MEDIA + "/" + image;
        assertError(send(request(path)), 404, "NOT_FOUND");
        publication(PROJECT + "/" + first + "/publish");
        publication(PROJECT + "/" + second + "/publish");
        assertPublicImage(image);
        publication(PROJECT + "/" + first + "/unpublish");
        assertPublicImage(image);
        publication(PROJECT + "/" + second + "/unpublish");
        assertError(send(request(path)), 404, "NOT_FOUND");

        long older = create(PROFILE, Map.of("fullName", "Older", "imageId", image));
        assertPublicImage(image);
        long newImage = uploadImage();
        long latest = create(PROFILE, Map.of("fullName", "Latest", "imageId", newImage));
        assertError(send(request(path)), 404, "NOT_FOUND");
        assertPublicImage(newImage);
        change(PROFILE, latest, Map.of("fullName", "Latest"));
        assertError(send(request(PUBLIC_MEDIA + "/" + newImage)), 404, "NOT_FOUND");
        assertError(send(request(path)), 404, "NOT_FOUND");
        remove(PROFILE, latest);
        assertPublicImage(image);
        change(PROFILE, older, Map.of("fullName", "Older"));
        assertError(send(request(path)), 404, "NOT_FOUND");
        assertTrue(assets.existsById(image));
    }

    @Test
    void certificateMediaCanBeImageOrPdfButOtherReferencesRequireTheRightType() throws Exception {
        signIn();
        refreshCsrf();
        long pdf = assertSuccessfulUpload(multipart(PDF));
        long image = uploadImage();
        long certificate = create(CERTIFICATION, Map.of("name", "Certificate", "issuer", "Example", "documentId", pdf));
        long resume = create(RESUME, Map.of("title", "Inactive", "documentId", pdf));
        assertPublicPdf(pdf); // This PDF is public because of the certificate, not the inactive resume.
        change(CERTIFICATION, certificate, Map.of("name", "Certificate", "issuer", "Example", "documentId", image));
        assertPublicImage(image);
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf)), 404, "NOT_FOUND");
        remove(CERTIFICATION, certificate);
        assertError(send(request(PUBLIC_MEDIA + "/" + image)), 404, "NOT_FOUND");

        // Deliberately bypass normal service validation to ensure bad database
        // associations cannot expose bytes using the wrong content role.
        long project = create(PROJECT, Map.of("title", "Wrong type", "slug", "wrong-type"));
        publication(PROJECT + "/" + project + "/publish");
        jdbc.update("UPDATE projects SET image_id = ? WHERE id = ?", pdf, project);
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf)), 404, "NOT_FOUND");
        long profile = create(PROFILE, Map.of("fullName", "Wrong type"));
        jdbc.update("UPDATE profiles SET image_id = ? WHERE id = ?", pdf, profile);
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf)), 404, "NOT_FOUND");
        publication(RESUME + "/" + resume + "/activate");
        assertPublicPdf(pdf);
        jdbc.update("UPDATE resumes SET document_id = ? WHERE id = ?", image, resume);
        assertError(send(request(PUBLIC_MEDIA + "/" + image)), 404, "NOT_FOUND");
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf)), 404, "NOT_FOUND");

        long other = create(CERTIFICATION, Map.of("name", "Unsupported type", "issuer", "Example", "documentId", image));
        jdbc.update("UPDATE media_assets SET content_type = 'text/plain' WHERE id = ?", image);
        assertError(send(request(PUBLIC_MEDIA + "/" + image)), 404, "NOT_FOUND");
        remove(CERTIFICATION, other);
    }

    @Test
    void publicDownloadsHandleCorruptOrMissingStorageWithoutExposingObjectKeys() throws Exception {
        signIn();
        refreshCsrf();
        long pdf = assertSuccessfulUpload(multipart(PDF));
        long resume = create(RESUME, Map.of("title", "Resume", "documentId", pdf));
        publication(RESUME + "/" + resume + "/activate");
        String key = assets.findById(pdf).orElseThrow().getObjectKey();
        Path blob = storageDirectory().resolve(key);
        String path = PUBLIC_MEDIA + "/" + pdf;
        assertPublicPdf(pdf);
        Files.writeString(blob, "x".repeat(PDF.length()));
        var corrupt = send(request(path));
        assertError(corrupt, 502, "STORAGE_INVALID_RESPONSE");
        assertTrue(corrupt.headers().firstValue("Content-Disposition").isEmpty());
        assertFalse(corrupt.body().contains(key));
        Files.delete(blob);
        var missing = send(request(path));
        assertError(missing, 404, "NOT_FOUND");
        assertTrue(missing.headers().firstValue("Content-Disposition").isEmpty());
        assertFalse(missing.body().contains(key));
    }

    private void assertPublicPdf(long id) throws Exception {
        var result = getBytes(PUBLIC_MEDIA + "/" + id, false);
        assertFile(result, PDF.getBytes(StandardCharsets.UTF_8), "application/pdf", "resume.pdf", "attachment");
        assertTrue(result.headers().firstValue("Set-Cookie").isEmpty());
    }

    private void assertPublicImage(long id) throws Exception {
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a6xoAAAAASUVORK5CYII=");
        var result = getBytes(PUBLIC_MEDIA + "/" + id, false);
        assertFile(result, png, "image/png", "portrait.png", "inline");
        assertTrue(result.headers().firstValue("Set-Cookie").isEmpty());
    }

    private JsonNode publicRead(String path) throws Exception {
        // Use a new anonymous request, even when the preceding setup used admin APIs.
        var result = send(request(PUBLIC_API + path));
        assertEquals(200, result.statusCode(), result.body());
        assertTrue(result.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        assertTrue(result.headers().firstValue("Set-Cookie").isEmpty());
        return mapper.readTree(result.body());
    }

    @Test
    void technologyCategoriesAndTechnologiesSupportCrudAndPagination() throws Exception {
        signIn();
        refreshCsrf();
        long backend = create(TECHNOLOGY_CATEGORY, Map.of("name", "Backend", "displayOrder", 2));
        long frontend = create(TECHNOLOGY_CATEGORY, Map.of("name", "Frontend", "displayOrder", 1));
        assertEquals(frontend, read(TECHNOLOGY_CATEGORY + "?page=0&size=1").get("items").get(0).get("id").asLong());
        assertEquals(backend, read(TECHNOLOGY_CATEGORY + "?page=1&size=1").get("items").get(0).get("id").asLong());
        assertEquals(2, read(TECHNOLOGY_CATEGORY).get("totalElements").asInt());
        assertError(get(TECHNOLOGY_CATEGORY + "?size=101"), 400, "BAD_REQUEST");
        assertError(post(TECHNOLOGY_CATEGORY, "{\"name\":\"Backend\"}"), 409, "CONFLICT");
        assertError(post(TECHNOLOGY_CATEGORY, "{\"name\":\" \"}"), 400, "VALIDATION_FAILED");

        var java = Map.<String, Object>of("name", "Java", "categoryId", backend, "iconKey", "java", "displayOrder", 1);
        long id = create(TECHNOLOGY, java);
        assertEquals(backend, read(TECHNOLOGY + "/" + id).get("categoryId").asLong());
        assertError(post(TECHNOLOGY, mapper.writeValueAsString(java)), 409, "CONFLICT");
        assertError(post(TECHNOLOGY, "{\"name\":\"Missing\",\"categoryId\":" + Long.MAX_VALUE + "}"), 404, "NOT_FOUND");
        assertError(delete(TECHNOLOGY_CATEGORY + "/" + backend), 409, "CONFLICT");

        change(TECHNOLOGY, id, Map.of("name", "Java 21", "categoryId", frontend));
        assertEquals("Java 21", read(TECHNOLOGY + "/" + id).get("name").asString());
        assertEquals(frontend, read(TECHNOLOGY + "/" + id).get("categoryId").asLong());
        change(TECHNOLOGY_CATEGORY, frontend, Map.of("name", "UI", "displayOrder", 0));
        assertEquals("UI", read(TECHNOLOGY_CATEGORY + "/" + frontend).get("name").asString());
        remove(TECHNOLOGY_CATEGORY, backend);
        remove(TECHNOLOGY, id);
        remove(TECHNOLOGY_CATEGORY, frontend);
        assertEquals(0, read(TECHNOLOGY).get("totalElements").asInt());
    }

    @Test
    void projectsRemainDraftsAndMaintainTechnologyAndImageReferences() throws Exception {
        signIn();
        refreshCsrf();
        long category = create(TECHNOLOGY_CATEGORY, Map.of("name", "Backend"));
        long tech = create(TECHNOLOGY, Map.of("name", "Java", "categoryId", category));
        long image = uploadImage();
        var request = Map.<String, Object>of("title", "Portfolio", "slug", "portfolio", "imageId", image,
                "githubUrl", "https://github.com/example/project", "technologyIds", List.of(tech));
        long id = create(PROJECT, request);
        var item = read(PROJECT + "/" + id);
        assertEquals("DRAFT", item.get("status").asString());
        assertEquals(tech, item.get("technologyIds").get(0).asLong());
        assertEquals(image, item.get("imageId").asLong());
        assertEquals(1, read(PROJECT).get("totalElements").asInt());
        assertEquals("PRIVATE", assets.findById(image).orElseThrow().getVisibility().name());

        assertError(post(PROJECT, mapper.writeValueAsString(request)), 409, "CONFLICT");
        assertError(post(PROJECT, "{\"title\":\"Bad\",\"slug\":\"Bad Slug\"}"), 400, "VALIDATION_FAILED");
        assertError(post(PROJECT, "{\"title\":\"Bad\",\"slug\":\"bad\",\"liveUrl\":\"javascript:alert(1)\"}"), 400, "VALIDATION_FAILED");
        assertError(post(PROJECT, "{\"title\":\"Bad\",\"slug\":\"bad\",\"technologyIds\":[" + Long.MAX_VALUE + "]}"), 404, "NOT_FOUND");
        assertError(delete(TECHNOLOGY + "/" + tech), 409, "CONFLICT");
        assertError(delete(MEDIA + "/" + image), 409, "CONFLICT");

        jdbc.update("UPDATE projects SET status = 'PUBLISHED' WHERE id = ?", id);
        assertError(put(PROJECT + "/" + id, mapper.writeValueAsString(request)), 409, "CONFLICT");
        assertError(delete(PROJECT + "/" + id), 409, "CONFLICT");
        jdbc.update("UPDATE projects SET status = 'DRAFT' WHERE id = ?", id);

        change(PROJECT, id, Map.of("title", "Updated", "slug", "portfolio-updated"));
        item = read(PROJECT + "/" + id);
        assertEquals("Updated", item.get("title").asString());
        assertTrue(item.get("technologyIds").isEmpty());
        assertTrue(item.get("imageId").isNull());
        remove(TECHNOLOGY, tech);
        remove(TECHNOLOGY_CATEGORY, category);
        remove(PROJECT, id);
        assertTrue(assets.existsById(image));
    }

    @Test
    void profilesAndSocialLinksSupportCrudWithReferenceProtection() throws Exception {
        signIn();
        refreshCsrf();
        long image = uploadImage();
        long id = create(PROFILE, Map.of("fullName", "Sam", "designation", "Engineer", "imageId", image,
                "email", "sam@example.org"));
        assertEquals(image, read(PROFILE + "/" + id).get("imageId").asLong());
        assertEquals(1, read(PROFILE).get("totalElements").asInt());
        assertError(post(PROFILE, "{\"fullName\":\"Test\",\"email\":\"invalid\"}"), 400, "VALIDATION_FAILED");

        long social = create(SOCIAL_LINK, Map.of("profileId", id, "platform", "GitHub", "url", "https://github.com/example"));
        assertEquals(id, read(SOCIAL_LINK + "/" + social).get("profileId").asLong());
        assertEquals(1, read(SOCIAL_LINK).get("totalElements").asInt());
        assertError(delete(PROFILE + "/" + id), 409, "CONFLICT");
        assertError(delete(MEDIA + "/" + image), 409, "CONFLICT");
        assertError(post(SOCIAL_LINK, "{\"profileId\":" + id + ",\"platform\":\"Site\",\"url\":\"http://example.org\"}"), 400, "VALIDATION_FAILED");

        change(SOCIAL_LINK, social, Map.of("profileId", id, "platform", "LinkedIn", "url", "https://linkedin.com/in/example"));
        change(PROFILE, id, Map.of("fullName", "Sam Weslie", "bio", "Backend developer"));
        assertEquals("Sam Weslie", read(PROFILE + "/" + id).get("fullName").asString());
        assertEquals("LinkedIn", read(SOCIAL_LINK + "/" + social).get("platform").asString());
        remove(SOCIAL_LINK, social);
        remove(PROFILE, id);
        assertTrue(assets.existsById(image));
    }

    @Test
    void certificationsAndResumesValidateDocumentsAndPreservePrivateStorage() throws Exception {
        signIn();
        refreshCsrf();
        long pdf = assertSuccessfulUpload(multipart(PDF));
        long image = uploadImage();
        long cert = create(CERTIFICATION, Map.of("name", "Certificate", "issuer", "SAP", "documentId", pdf,
                "issuedDate", "2026-01-01", "expiryDate", "2027-01-01"));
        long resume = create(RESUME, Map.of("title", "Resume", "documentId", pdf));
        assertEquals(pdf, read(CERTIFICATION + "/" + cert).get("documentId").asLong());
        assertEquals(1, read(CERTIFICATION).get("totalElements").asInt());
        assertFalse(read(RESUME + "/" + resume).get("active").asBoolean());
        assertEquals(1, read(RESUME).get("totalElements").asInt());
        assertError(delete(MEDIA + "/" + pdf), 409, "CONFLICT");
        assertError(post(RESUME, "{\"title\":\"Invalid\",\"documentId\":" + image + "}"), 400, "BAD_REQUEST");
        assertError(post(PROFILE, "{\"fullName\":\"Invalid\",\"imageId\":" + pdf + "}"), 400, "BAD_REQUEST");
        assertError(post(RESUME, "{\"title\":\"Missing file\"}"), 400, "VALIDATION_FAILED");
        assertError(post(CERTIFICATION, "{\"name\":\"Bad\",\"issuer\":\"Test\",\"issuedDate\":\"2027-01-01\",\"expiryDate\":\"2026-01-01\"}"), 400, "BAD_REQUEST");

        jdbc.update("UPDATE media_assets SET status = 'PENDING' WHERE id = ?", image);
        assertError(post(PROFILE, "{\"fullName\":\"Pending\",\"imageId\":" + image + "}"), 409, "CONFLICT");
        jdbc.update("UPDATE media_assets SET status = 'READY' WHERE id = ?", image);

        change(CERTIFICATION, cert, Map.of("name", "Updated Certificate", "issuer", "SAP", "documentId", image));
        change(RESUME, resume, Map.of("title", "Updated Resume", "documentId", pdf));
        assertEquals(image, read(CERTIFICATION + "/" + cert).get("documentId").asLong());
        assertEquals("Updated Resume", read(RESUME + "/" + resume).get("title").asString());
        jdbc.update("UPDATE resumes SET active = TRUE WHERE id = ?", resume);
        assertError(delete(RESUME + "/" + resume), 409, "CONFLICT");
        assertError(put(RESUME + "/" + resume, "{\"title\":\"Active\",\"documentId\":" + pdf + "}"), 409, "CONFLICT");
        jdbc.update("UPDATE resumes SET active = FALSE WHERE id = ?", resume);
        remove(CERTIFICATION, cert);
        remove(RESUME, resume);
        assertTrue(assets.existsById(pdf));
        assertTrue(assets.existsById(image));
        assertError(send(request(PUBLIC_MEDIA + "/" + pdf)), 404, "NOT_FOUND");
    }

    @Test
    void educationAndExperienceSupportCrudAndDateValidation() throws Exception {
        signIn();
        refreshCsrf();
        long education = create(EDUCATION, Map.of("institution", "College", "degree", "B.E.",
                "startDate", "2022-06-01", "endDate", "2026-05-01"));
        long experience = create(EXPERIENCE, Map.of("company", "Example", "designation", "Engineer",
                "startDate", "2026-06-01", "currentJob", true));
        assertEquals("College", read(EDUCATION + "/" + education).get("institution").asString());
        assertTrue(read(EXPERIENCE + "/" + experience).get("currentJob").asBoolean());
        assertEquals(1, read(EDUCATION).get("totalElements").asInt());
        assertEquals(1, read(EXPERIENCE).get("totalElements").asInt());

        assertError(post(EDUCATION, "{\"institution\":\"Test\",\"degree\":\"Test\",\"startDate\":\"2027-01-01\",\"endDate\":\"2026-01-01\"}"), 400, "BAD_REQUEST");
        assertError(post(EXPERIENCE, "{\"company\":\"Test\",\"designation\":\"Engineer\",\"currentJob\":true,\"endDate\":\"2026-01-01\"}"), 400, "BAD_REQUEST");
        change(EDUCATION, education, Map.of("institution", "College", "degree", "B.E.", "specialization", "CSE"));
        change(EXPERIENCE, experience, Map.of("company", "Example", "designation", "Senior Engineer", "currentJob", false,
                "startDate", "2026-06-01", "endDate", "2026-12-01"));
        assertEquals("CSE", read(EDUCATION + "/" + education).get("specialization").asString());
        assertEquals("Senior Engineer", read(EXPERIENCE + "/" + experience).get("designation").asString());
        remove(EDUCATION, education);
        remove(EXPERIENCE, experience);
    }

    private long uploadImage() throws Exception {
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a6xoAAAAASUVORK5CYII=");
        var result = multipart("portrait.png", "image/png", png);
        assertEquals(201, result.statusCode(), result.body());
        return mapper.readTree(result.body()).get("id").asLong();
    }

    private long create(String path, Map<String, ?> request) throws Exception {
        var response = post(path, mapper.writeValueAsString(request));
        assertEquals(201, response.statusCode(), response.body());
        var data = mapper.readTree(response.body());
        assertTrue(data.get("id").asLong() > 0);
        assertTrue(data.path("objectKey").isMissingNode());
        assertTrue(response.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        assertFalse(data.get("createdAt").isNull());
        return data.get("id").asLong();
    }

    private JsonNode read(String path) throws Exception {
        var response = get(path);
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        return mapper.readTree(response.body());
    }

    private void change(String path, long id, Map<String, ?> request) throws Exception {
        var result = put(path + "/" + id, mapper.writeValueAsString(request));
        assertEquals(200, result.statusCode(), result.body());
        assertEquals(id, mapper.readTree(result.body()).get("id").asLong());
    }

    private void remove(String path, long id) throws Exception {
        assertEquals(204, delete(path + "/" + id).statusCode());
        assertError(get(path + "/" + id), 404, "NOT_FOUND");
    }

    private HttpResponse<String> put(String path, String body) throws Exception {
        var builder = request(path).header("Content-Type", "application/json");
        if (cookie != null) {
            builder.header("Cookie", cookie);
        }
        if (token != null) {
            builder.header("X-CSRF-TOKEN", token);
        }
        return send(builder.PUT(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<byte[]> getBytes(String path, boolean authenticated) throws Exception {
        var request = request(path);
        if (authenticated) {
            request.header("Cookie", cookie);
        }
        return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private void assertFile(HttpResponse<byte[]> result, byte[] expected, String type, String name, String disposition) {
        assertEquals(200, result.statusCode());
        assertArrayEquals(expected, result.body());
        assertEquals(type, result.headers().firstValue("Content-Type").orElseThrow());
        assertEquals(expected.length, result.headers().firstValueAsLong("Content-Length").orElseThrow());
        assertEquals("nosniff", result.headers().firstValue("X-Content-Type-Options").orElseThrow());
        assertTrue(result.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        var header = ContentDisposition.parse(result.headers().firstValue("Content-Disposition").orElseThrow());
        assertEquals(disposition, header.getType());
        assertEquals(name, header.getFilename());
        assertTrue(result.headers().firstValue("Location").isEmpty());
    }

    private long assertSuccessfulUpload(HttpResponse<String> result) throws IOException {
        assertEquals(201, result.statusCode(), result.body());
        var data = mapper.readTree(result.body());
        long id = data.get("id").asLong();
        assertTrue(id > 0);
        assertEquals("resume.pdf", data.get("fileName").asString());
        assertEquals("application/pdf", data.get("contentType").asString());
        assertEquals(PDF.getBytes(StandardCharsets.UTF_8).length, data.get("fileSize").asLong());
        assertEquals("READY", data.get("status").asString());
        assertEquals("PRIVATE", data.get("visibility").asString());
        assertTrue(data.path("objectKey").isMissingNode());
        assertTrue(data.path("url").isMissingNode());
        assertTrue(result.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));

        var asset = assets.findById(id).orElseThrow();
        assertEquals("resume.pdf", asset.getFileName());
        assertEquals("application/pdf", asset.getContentType());
        assertEquals(PDF.getBytes(StandardCharsets.UTF_8).length, asset.getFileSize().longValue());
        assertEquals(MediaStatus.READY, asset.getStatus());
        assertEquals("PRIVATE", asset.getVisibility().name());
        assertNotNull(asset.getCreatedAt());
        assertNotNull(asset.getUpdatedAt());
        String key = asset.getObjectKey();
        assertEquals(UUID.fromString(key).toString(), key);
        assertFalse(result.body().contains(key));
        assertArrayEquals(PDF.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(storageDirectory().resolve(key)));
        return id;
    }

    private static Path storageDirectory() {
        return temp.resolve("media");
    }

    private void assertNoMedia() throws IOException {
        assertEquals(0, assets.count());
        try (var files = Files.list(storageDirectory())) {
            assertEquals(0, files.count());
        }
    }

    // Keep the same enabled account, session and CSRF token to isolate the role check.
    private <S extends Session> void replaceRole(SessionRepository<S> repository) {
        String sessionId = jdbc.queryForObject(
                "SELECT session_id FROM spring_session WHERE principal_name = ?", String.class, EMAIL);
        S session = repository.findById(sessionId);
        assertNotNull(session);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                EMAIL, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        repository.save(session);
    }

    @Test
    void disablingAdminInvalidatesExistingSession() throws Exception {
        signIn();
        jdbc.update("UPDATE admins SET enabled = FALSE");
        assertError(get(AUTH + "/me"), 403, "FORBIDDEN");
        jdbc.update("UPDATE admins SET enabled = TRUE");
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
    }

    @Test
    void expiredSessionCannotBeReused() throws Exception {
        signIn();
        jdbc.update("UPDATE spring_session SET last_access_time = 0, expiry_time = 0");
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
    }

    @Test
    void loginThrottleAppliesAcrossUsernamesAndIgnoresForwardedHeaders() throws Exception {
        refreshCsrf();
        for (int i = 0; i < 5; i++) {
            assertError(login("test" + i + "@example.org", "wrong"), 401, "INVALID_CREDENTIALS");
        }
        var limited = send(request(AUTH + "/login").header("X-Forwarded-For", "192.0.2.1")
                .header("Cookie", cookie).header("X-CSRF-TOKEN", token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(credentials(EMAIL, PASSWORD))));
        assertError(limited, 429, "TOO_MANY_REQUESTS");
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
    }

    @Test
    void publicAccessIsLimitedToExplicitRoutesAndMethods() throws Exception {
        assertEquals(200, get("/actuator/health").statusCode());
        assertEquals(200, get(PORTFOLIO).statusCode());
        assertEquals(200, get(PUBLIC_PROJECT + "/sample").statusCode());
        assertError(get(PUBLIC_MEDIA + "/1"), 404, "NOT_FOUND");
        assertError(get(PUBLIC_MEDIA), 401, "UNAUTHORIZED");
        assertEquals(200, post(WESMIND + "/chat", "{}").statusCode());
        assertError(get(PROJECT), 401, "UNAUTHORIZED");
        assertError(get(AUTH + "/me"), 401, "UNAUTHORIZED");
        assertError(get(PUBLIC_PROJECT + "/sample/preview"), 401, "UNAUTHORIZED");
        refreshCsrf();
        assertError(post(PROJECT, "{}"), 401, "UNAUTHORIZED");
        assertError(post(AUTH + "/logout", ""), 401, "UNAUTHORIZED");
        assertError(post(AUTH + "/register", "{}"), 401, "UNAUTHORIZED");
        signIn();
        assertError(get("/actuator/info"), 403, "FORBIDDEN");
        assertError(get(WESMIND + "/chat"), 403, "FORBIDDEN");
        assertError(get("/unlisted"), 403, "FORBIDDEN");
    }

    @Test
    void corsAllowsOnlyConfiguredOriginsWithCredentials() throws Exception {
        var allowed = preflight("https://studio.example.org");
        assertEquals(200, allowed.statusCode());
        assertEquals("https://studio.example.org", allowed.headers()
                .firstValue("Access-Control-Allow-Origin").orElseThrow());
        assertEquals("true", allowed.headers().firstValue("Access-Control-Allow-Credentials").orElseThrow());
        var denied = preflight("https://untrusted.example.org");
        assertEquals(403, denied.statusCode());
        assertTrue(denied.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
    }

    private void signIn() throws Exception {
        refreshCsrf();
        var login = login(EMAIL, PASSWORD);
        assertEquals(200, login.statusCode(), login.body());
        cookie = sessionCookie(login);
    }

    private void refreshCsrf() throws Exception {
        var result = get(AUTH + "/csrf");
        assertEquals(200, result.statusCode(), result.body());
        if (cookie == null) {
            cookie = sessionCookie(result);
        }
        JsonNode json = mapper.readTree(result.body());
        assertEquals("X-CSRF-TOKEN", json.get("headerName").asString());
        token = json.get("token").asString();
        assertFalse(token.isBlank());
    }

    private String sessionCookie(HttpResponse<String> response) {
        String header = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertTrue(header.startsWith("STUDIO_SESSION="));
        assertTrue(header.contains("HttpOnly"));
        assertTrue(header.contains("Secure"));
        assertTrue(header.contains("SameSite=Lax"));
        return header.split(";", 2)[0];
    }

    private String credentials(String email, String password) {
        return mapper.writeValueAsString(Map.of("email", email, "password", password));
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        return post(AUTH + "/login", credentials(email, password));
    }

    private void assertError(HttpResponse<String> result, int status, String code) {
        assertEquals(status, result.statusCode(), result.body());
        var error = mapper.readTree(result.body());
        assertEquals(status, error.get("status").asInt());
        assertEquals(code, error.get("code").asString());
        assertEquals(result.headers().firstValue(RequestIdFilter.HEADER).orElseThrow(),
                error.get("requestId").asString());
        assertTrue(error.get("fieldErrors").isArray());
        assertFalse(result.body().contains(PASSWORD));
    }

    private HttpResponse<String> preflight(String origin) throws Exception {
        return send(request(AUTH + "/login").header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Content-Type, X-CSRF-TOKEN")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = request(path);
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return send(request);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        var request = request(path).header("Content-Type", "application/json");
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        if (token != null) {
            request.header("X-CSRF-TOKEN", token);
        }
        return send(request.POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> multipart(String contents) throws Exception {
        return multipart("resume.pdf", "application/pdf",
                contents == null ? null : contents.getBytes(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> multipart(String name, String type, byte[] contents) throws Exception {
        String boundary = UUID.randomUUID().toString();
        // Even an explicit visibility field cannot publish a new asset.
        var body = new ByteArrayOutputStream();
        body.writeBytes(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"visibility\"\r\n\r\nPUBLIC\r\n")
                .getBytes(StandardCharsets.UTF_8));
        if (contents != null) {
            body.writeBytes(("--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"" + name + "\"\r\n"
                    + "Content-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.writeBytes(contents);
            body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        body.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return send(request(MEDIA + "/uploads")
                .header("Cookie", cookie)
                .header("X-CSRF-TOKEN", token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws IOException, InterruptedException {
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    // Test-only routes for the public portfolio and chat APIs, which belong to later phases.
    @TestComponent
    @RestController
    static class Routes {

        @GetMapping({PORTFOLIO, PUBLIC_PROJECT + "/{slug}"})
        String read() {
            return "OK";
        }

        @PostMapping(WESMIND + "/chat")
        String write() {
            return "OK";
        }
    }
}
