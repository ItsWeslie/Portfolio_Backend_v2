package com.weslie.portfolio.service;

import com.weslie.portfolio.controller.dashboard.MediaController;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.exception.GlobalExceptionHandler;
import com.weslie.portfolio.service.dashboard.MediaDeletionService;
import com.weslie.portfolio.strategy.StorageStrategy;
import com.weslie.portfolio.strategy.VercelBlobStrategy;
import com.weslie.portfolio.validation.FileValidator;
import com.weslie.portfolio.model.MediaAsset;
import com.weslie.portfolio.repository.MediaAssetRepo;
import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.enums.MediaVisibility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static com.weslie.portfolio.api.APIConstants.MEDIA;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BlobServiceTest {

    private static final String CHECK = MEDIA + "/storage/check";
    private static final String LIST = "https://vercel.com/api/blob?limit=1";
    private final String token = "vercel_blob_rw_teststore_" + UUID.randomUUID();
    private MockRestServiceServer server;
    private RestClient client;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    private MockMvc mvc(String credential) {
        var service = new BlobService(new VercelBlobStrategy(client, credential), new FileValidator("10MB"));
        return MockMvcBuilders.standaloneSetup(new MediaController(service, mock(MediaService.class), mock(MediaDeletionService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"blobs":[],"hasMore":false}
            """,
            """
            {"blobs":[{"pathname":"private.pdf","url":"https://private.example.org"}],"hasMore":true}
            """
    })
    void checksOnePageWithoutReturningPrivateMetadata(String body) throws Exception {
        server.expect(requestTo(LIST))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + token))
                .andExpect(header("x-vercel-blob-store-id", "teststore"))
                .andExpect(header("x-api-version", "13"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        mvc(token).perform(get(CHECK))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("vercel-blob"))
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(content().string(not(containsString("private"))))
                .andExpect(content().string(not(containsString(token))));
    }

    @Test
    void downloadsPrivateVercelBlobThroughMediaId() throws Exception {
        UUID key = UUID.randomUUID();
        byte[] data = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        server.expect(requestTo("https://teststore.private.blob.vercel-storage.com/" + key))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + token))
                .andRespond(withSuccess(data, MediaType.APPLICATION_PDF));

        var service = new BlobService(new VercelBlobStrategy(client, token), new FileValidator("1KB"));
        var repo = mock(MediaAssetRepo.class);
        when(repo.findById(41L)).thenReturn(Optional.of(MediaAsset.builder()
                .id(41L).objectKey(key.toString()).fileName("Resume.pdf")
                .contentType("application/pdf").fileSize((long) data.length)
                .status(MediaStatus.READY).visibility(MediaVisibility.PRIVATE).build()));
        var mvc = MockMvcBuilders.standaloneSetup(new MediaController(service, new MediaService(service, repo), mock(MediaDeletionService.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        mvc.perform(get(MEDIA + "/41/download"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(data))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", containsString("no-store")));
    }

    @ParameterizedTest
    @CsvSource({
            "Resume.pdf, text/html, 14",
            "Resume.png, application/pdf, 14",
            "'../Resume.pdf', application/pdf, 14",
            "Resume.pdf, application/pdf, 1025",
            "Resume.pdf, application/pdf, 0"
    })
    void invalidStoredMetadataDoesNotReachStorage(String name, String type, long size) {
        var storage = mock(StorageStrategy.class);
        var service = new BlobService(storage, new FileValidator("1KB"));
        var error = assertThrows(ApiException.class,
                () -> service.download(UUID.randomUUID().toString(), name, type, size));
        assertEquals(ErrorCode.STORAGE_INVALID_RESPONSE, error.code());
        verifyNoInteractions(storage);
    }

    @Test
    void invalidFileNeverReachesStorage() {
        var storage = mock(StorageStrategy.class);
        var service = new BlobService(storage, new FileValidator("128B"));
        var invalid = new MockMultipartFile("file", "resume.pdf", "application/pdf", new byte[]{1, 2, 3});
        assertEquals(ErrorCode.INVALID_FILE, assertThrows(ApiException.class, () -> service.upload(invalid)).code());
        verifyNoInteractions(storage);
    }

    @Test
    void uploadsUsingValidatedTypeAndGeneratedKey() throws Exception {
        var storage = mock(StorageStrategy.class);
        var service = new BlobService(storage, new FileValidator("128B"));
        byte[] data = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        var result = service.upload(new MockMultipartFile("file", "Resume.PDF", "application/octet-stream", data));
        assertEquals("Resume.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType());
        assertEquals(data.length, result.fileSize());
        var content = org.mockito.ArgumentCaptor.forClass(org.springframework.core.io.Resource.class);
        verify(storage).upload(eq(UUID.fromString(result.objectKey())), content.capture(), eq(MediaType.APPLICATION_PDF));
        try (var input = content.getValue().getInputStream()) {
            assertArrayEquals(data, input.readAllBytes());
        }
    }

    @Test
    void invalidConfigurationNeverMakesAnExternalRequest() throws Exception {
        mvc("  ").perform(get(CHECK))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("STORAGE_NOT_CONFIGURED"));
        mvc("malformed").perform(get(CHECK))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("STORAGE_ACCESS_DENIED"));
    }

    @ParameterizedTest
    @CsvSource({
            "401, 502, STORAGE_ACCESS_DENIED",
            "403, 502, STORAGE_ACCESS_DENIED",
            "429, 503, STORAGE_UNAVAILABLE",
            "500, 503, STORAGE_UNAVAILABLE",
            "302, 502, STORAGE_INVALID_RESPONSE"
    })
    void keepsUpstreamErrorsPrivate(int upstream, int expected, String code) throws Exception {
        server.expect(requestTo(LIST)).andRespond(withStatus(HttpStatus.valueOf(upstream))
                .body("sensitive upstream details " + token));

        mvc(token).perform(get(CHECK))
                .andExpect(status().is(expected))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(content().string(not(containsString("sensitive"))))
                .andExpect(content().string(not(containsString(token))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"blobs\":null}", "invalid json", ""})
    void rejectsInvalidListings(String body) throws Exception {
        server.expect(requestTo(LIST)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        mvc(token).perform(get(CHECK))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("STORAGE_INVALID_RESPONSE"));
    }

    @Test
    void reportsTimeoutWithoutRevealingDetails() throws Exception {
        server.expect(requestTo(LIST)).andRespond(withException(new SocketTimeoutException(token)));
        mvc(token).perform(get(CHECK))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("STORAGE_UNAVAILABLE"))
                .andExpect(content().string(not(containsString(token))));
    }
}
