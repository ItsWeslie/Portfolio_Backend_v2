package com.weslie.portfolio.security;

import com.github.benmanes.caffeine.cache.LoadingCache;
import com.weslie.portfolio.config.AdminBootstrap;
import com.weslie.portfolio.config.RequestIdFilter;
import com.weslie.portfolio.config.TestContainerConfig;
import com.weslie.portfolio.validation.FileValidator;
import io.github.bucket4j.Bucket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.weslie.portfolio.api.APIConstants.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "studio.allowed-origins=https://studio.example.org",
        "server.servlet.session.cookie.secure=true",
        "spring.session.timeout=30m",
        "spring.servlet.multipart.max-file-size=1KB",
        "spring.servlet.multipart.max-request-size=2KB"
})
@ActiveProfiles("test")
@Import({TestContainerConfig.class, AuthIntegrationTest.Routes.class})
class AuthIntegrationTest {

    private static final String EMAIL = "admin@example.org";
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @DynamicPropertySource
    static void bootstrapCredentials(DynamicPropertyRegistry registry) {
        registry.add("studio.bootstrap.email", () -> "  ADMIN@EXAMPLE.ORG  ");
        registry.add("studio.bootstrap.password", () -> PASSWORD);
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

    private String cookie;
    private String token;

    @BeforeEach
    void reset() {
        assertEquals("portfolio_test", jdbc.queryForObject("SELECT current_database()", String.class));
        jdbc.update("DELETE FROM spring_session");
        assertEquals(1, jdbc.update("UPDATE admins SET enabled = TRUE WHERE email = ?", EMAIL));
        loginBuckets.invalidateAll();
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
        assertEquals(200, post(PROJECT, "{}").statusCode());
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
        assertError(post(PROJECT, "{}"), 403, "FORBIDDEN");
    }

    @Test
    void multipartValidationAndServletLimitsUseStandardErrors() throws Exception {
        signIn();
        refreshCsrf();
        assertEquals(200, multipart("%PDF-1.7\n%%EOF").statusCode());
        assertError(multipart("<html>wrong format</html>"), 400, "INVALID_FILE");
        assertError(multipart("%PDF-1.7\n" + "x".repeat(1024)), 413, "FILE_TOO_LARGE");
        assertError(multipart("%PDF-1.7\n" + "x".repeat(2048)), 413, "FILE_TOO_LARGE");
    }

    @Test
    void storageCheckRequiresAdminAndWorksWithoutLiveCredentials() throws Exception {
        assertError(get(MEDIA + "/storage/check"), 401, "UNAUTHORIZED");
        signIn();
        assertError(get(MEDIA + "/storage/check"), 503, "STORAGE_NOT_CONFIGURED");
        assertEquals(200, get("/actuator/health").statusCode());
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
        assertEquals(200, get(PUBLIC_MEDIA + "/1").statusCode());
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
        String boundary = UUID.randomUUID().toString();
        String body = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"resume.pdf\"\r\n"
                + "Content-Type: application/pdf\r\n\r\n"
                + contents + "\r\n--" + boundary + "--\r\n";
        return send(request(MEDIA + "/validation-fixture")
                .header("Cookie", cookie)
                .header("X-CSRF-TOKEN", token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws IOException, InterruptedException {
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    // Test-only routes. The actual upload, content and chat APIs belong to later phases.
    @TestComponent
    @RestController
    static class Routes {
        @Autowired
        private FileValidator validator;

        @PostMapping(value = MEDIA + "/validation-fixture", consumes = "multipart/form-data")
        void validate(@RequestPart("file") MultipartFile file) {
            validator.validate(file);
        }

        @GetMapping({PORTFOLIO, PUBLIC_PROJECT + "/{slug}", PUBLIC_MEDIA + "/{id}"})
        String read() {
            return "OK";
        }

        @PostMapping({WESMIND + "/chat", PROJECT})
        String write() {
            return "OK";
        }
    }
}
