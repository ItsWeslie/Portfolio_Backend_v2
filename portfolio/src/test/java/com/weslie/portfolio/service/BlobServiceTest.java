package com.weslie.portfolio.service;

import com.weslie.portfolio.controller.MediaController;
import com.weslie.portfolio.exception.GlobalExceptionHandler;
import com.weslie.portfolio.strategy.VercelBlobStrategy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.UUID;

import static com.weslie.portfolio.api.APIConstants.MEDIA;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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
        var service = new BlobService(new VercelBlobStrategy(client, credential));
        return MockMvcBuilders.standaloneSetup(new MediaController(service))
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
