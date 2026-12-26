package com.weslie.portfolio.strategy;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.io.OutputStream;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public class VercelBlobStrategy implements StorageStrategy {

    private static final String API = "https://vercel.com/api/blob";
    private static final Pattern TOKEN = Pattern.compile("vercel_blob_rw_([a-zA-Z0-9-]{1,63})_\\p{Graph}+");

    private final RestClient client;
    private final String token;

    public VercelBlobStrategy(RestClient client, String token) {
        this.client = client;
        this.token = token.strip();
    }

    @Override
    public String provider() {
        return "vercel-blob";
    }

    @Override
    public void check() {
        JsonNode result = execute(() -> api(client.get().uri(URI.create(API + "?limit=1")))
                .body(JsonNode.class));
        if (result == null || !result.path("blobs").isArray()) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }
    }

    @Override
    public void upload(UUID key, Resource content, MediaType type) {
        JsonNode result = execute(() -> api(client.put().uri(URI.create(API + "/?pathname=" + key))
                .header("x-vercel-blob-access", "private")
                .header("x-add-random-suffix", "0")
                .header("x-allow-overwrite", "0")
                .header("x-content-type", type.toString())
                .contentType(type)
                .body(content)).body(JsonNode.class));

        if (result == null || !key.toString().equals(result.path("pathname").asString(""))) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }
    }

    @Override
    public void download(UUID key, OutputStream output) {
        // Derive the private host from the token. Never send credentials to a stored or supplied URL.
        String host = storeId().toLowerCase(Locale.ROOT) + ".private.blob.vercel-storage.com";
        execute(() -> client.get().uri(URI.create("https://" + host + "/" + key))
                .headers(headers -> headers.setBearerAuth(token))
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status == 404) {
                        throw new ApiException(ErrorCode.NOT_FOUND);
                    }
                    if (status != 200) {
                        throw new ApiException(errorFor(status));
                    }
                    return response.getBody().transferTo(output);
                }));
    }

    @Override
    public void delete(UUID key) {
        execute(() -> api(client.post().uri(URI.create(API + "/delete"))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("urls", List.of(key.toString())))).toBodilessEntity());
    }

    private RestClient.ResponseSpec api(RestClient.RequestHeadersSpec<?> request) {
        return request.header("x-vercel-blob-store-id", storeId())
                .header("x-api-version", "13")
                .headers(headers -> headers.setBearerAuth(token))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(status -> !status.is2xxSuccessful(), (req, response) -> {
                    throw new ApiException(errorFor(response.getStatusCode().value()));
                });
    }

    private String storeId() {
        if (token.isEmpty()) {
            throw new ApiException(ErrorCode.STORAGE_NOT_CONFIGURED);
        }
        var matcher = TOKEN.matcher(token);
        if (!matcher.matches()) {
            throw new ApiException(ErrorCode.STORAGE_ACCESS_DENIED);
        }
        return matcher.group(1);
    }

    private static <T> T execute(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (ResourceAccessException ex) {
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        } catch (RestClientException ex) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }
    }

    private static ErrorCode errorFor(int status) {
        return switch (status) {
            case 401, 403 -> ErrorCode.STORAGE_ACCESS_DENIED;
            case 409, 412 -> ErrorCode.CONFLICT;
            case 429 -> ErrorCode.STORAGE_UNAVAILABLE;
            default -> status >= 500 ? ErrorCode.STORAGE_UNAVAILABLE : ErrorCode.STORAGE_INVALID_RESPONSE;
        };
    }
}
