package com.weslie.portfolio.strategy;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayOutputStream;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.HttpMethod.*;
import static org.springframework.http.MediaType.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class VercelBlobStrategyTest {

    private static final String API = "https://vercel.com/api/blob";
    private static final byte[] DATA = {0, 42, -1};
    private final UUID key = UUID.randomUUID();
    private final String token = "vercel_blob_rw_TestStore_" + UUID.randomUUID();
    private final String privateUrl = "https://teststore.private.blob.vercel-storage.com/" + key;
    private MockRestServiceServer server;
    private VercelBlobStrategy storage;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        storage = new VercelBlobStrategy(builder.build(), token);
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void uploadsPrivateBytesWithoutOverwriteOrSuffix() {
        server.expect(requestTo(API + "/?pathname=" + key))
                .andExpect(method(PUT))
                .andExpect(header("Authorization", "Bearer " + token))
                .andExpect(header("x-vercel-blob-store-id", "TestStore"))
                .andExpect(header("x-api-version", "13"))
                .andExpect(header("x-vercel-blob-access", "private"))
                .andExpect(header("x-add-random-suffix", "0"))
                .andExpect(header("x-allow-overwrite", "0"))
                .andExpect(header("x-content-type", "application/pdf"))
                .andExpect(content().bytes(DATA))
                .andRespond(withSuccess("{\"pathname\":\"" + key + "\"}", APPLICATION_JSON));

        storage.upload(key, new ByteArrayResource(DATA), APPLICATION_PDF);
    }

    @Test
    void rejectsUnexpectedUploadKey() {
        server.expect(requestTo(API + "/?pathname=" + key))
                .andRespond(withSuccess("{\"pathname\":\"other\"}", APPLICATION_JSON));

        assertEquals(ErrorCode.STORAGE_INVALID_RESPONSE, assertThrows(ApiException.class,
                () -> storage.upload(key, new ByteArrayResource(DATA), APPLICATION_PDF)).code());
    }

    @Test
    void streamsBytesOnlyFromTokenDerivedPrivateHost() {
        server.expect(requestTo(privateUrl))
                .andExpect(method(GET))
                .andExpect(header("Authorization", "Bearer " + token))
                .andRespond(withSuccess(DATA, APPLICATION_PDF));

        var output = new ByteArrayOutputStream();
        storage.download(key, output);
        assertArrayEquals(DATA, output.toByteArray());
    }

    @ParameterizedTest
    @CsvSource({"404, NOT_FOUND", "403, STORAGE_ACCESS_DENIED", "302, STORAGE_INVALID_RESPONSE",
            "500, STORAGE_UNAVAILABLE"})
    void neverStreamsErrorsOrRedirects(int status, ErrorCode expected) {
        server.expect(requestTo(privateUrl)).andRespond(withStatus(HttpStatus.valueOf(status)).body(token));
        var output = new ByteArrayOutputStream();
        var error = assertThrows(ApiException.class, () -> storage.download(key, output));
        assertEquals(expected, error.code());
        assertFalse(error.getMessage().contains(token));
        assertEquals(0, output.size());
    }

    @Test
    void deletesOneKeyInTheConfiguredStore() {
        server.expect(requestTo(API + "/delete"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer " + token))
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(header("x-vercel-blob-store-id", "TestStore"))
                .andExpect(header("x-api-version", "13"))
                .andExpect(content().json("{\"urls\":[\"" + key + "\"]}"))
                .andRespond(withSuccess("{}", APPLICATION_JSON));

        storage.delete(key);
    }

    @ParameterizedTest
    @CsvSource({"403, STORAGE_ACCESS_DENIED", "429, STORAGE_UNAVAILABLE",
            "500, STORAGE_UNAVAILABLE", "302, STORAGE_INVALID_RESPONSE"})
    void deletionFailuresAreReportedForRetry(int status, ErrorCode expected) {
        server.expect(requestTo(API + "/delete"))
                .andExpect(method(POST))
                .andRespond(withStatus(HttpStatus.valueOf(status)).body(token));

        var error = assertThrows(ApiException.class, () -> storage.delete(key));
        assertEquals(expected, error.code());
        assertFalse(error.getMessage().contains(token));
    }

    @Test
    void rejectsHostInjectionBeforeAnyNetworkRequest() {
        var builder = RestClient.builder();
        var unused = MockRestServiceServer.bindTo(builder).build();
        var malformed = new VercelBlobStrategy(builder.build(), "vercel_blob_rw_wrong.example/path_secret");
        assertEquals(ErrorCode.STORAGE_ACCESS_DENIED, assertThrows(ApiException.class,
                () -> malformed.download(key, new ByteArrayOutputStream())).code());
        unused.verify();
    }
}
