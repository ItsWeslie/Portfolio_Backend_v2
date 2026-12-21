package com.weslie.portfolio.service;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.net.URI;

@Service
public class BlobService {

    // Use the same list endpoint and protocol version as Vercel's Blob SDK.
    private static final URI LIST_ONE = URI.create("https://vercel.com/api/blob?limit=1");
    private final RestClient client;
    private final String token;

    public BlobService(@Qualifier("blobClient") RestClient client, @Value("${studio.blob.token}") String token) {
        this.client = client;
        this.token = token.strip();
    }

    public void check() {
        if (token.isEmpty()) {
            throw new ApiException(ErrorCode.STORAGE_NOT_CONFIGURED);
        }

        // Read-write tokens carry the store ID in their fourth underscore-separated field.
        String[] parts = token.split("_", 5);
        if (parts.length != 5 || parts[3].isEmpty() || parts[4].isEmpty()
                || !token.startsWith("vercel_blob_rw_") || !token.matches("\\p{Graph}+")) {
            throw new ApiException(ErrorCode.STORAGE_ACCESS_DENIED);
        }

        try {
            JsonNode result = client.get().uri(LIST_ONE)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(token))
                    .header("x-vercel-blob-store-id", parts[3])
                    .header("x-api-version", "13")
                    .retrieve()
                    .onStatus(status -> status.value() != 200, (request, response) -> {
                        throw new ApiException(errorFor(response.getStatusCode().value()));
                    })
                    .body(JsonNode.class);

            if (result == null || !result.path("blobs").isArray()) {
                throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
            }
        } catch (ResourceAccessException ex) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        } catch (RestClientException ex) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }
    }

    private static ErrorCode errorFor(int status) {
        return switch (status) {
            case 401, 403 -> ErrorCode.STORAGE_ACCESS_DENIED;
            case 429 -> ErrorCode.STORAGE_UNAVAILABLE;
            default -> status >= 500 ? ErrorCode.STORAGE_UNAVAILABLE : ErrorCode.STORAGE_INVALID_RESPONSE;
        };
    }
}
