package com.weslie.portfolio.config;

import com.weslie.portfolio.strategy.LocalStorageStrategy;
import com.weslie.portfolio.strategy.StorageStrategy;
import com.weslie.portfolio.strategy.VercelBlobStrategy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class BlobConfig {

    @Bean
    @ConditionalOnProperty(name = "studio.storage.provider", havingValue = "local")
    StorageStrategy localStorage(@Value("${studio.storage.local-directory}") Path directory) {
        return new LocalStorageStrategy(directory);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "studio.storage.provider", havingValue = "vercel-blob", matchIfMissing = true)
    static class VercelConfig {

        @Bean
        HttpClient blobHttpClient() {
            return HttpClient
                    .newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
        }

        @Bean
        StorageStrategy vercelStorage(HttpClient blobHttpClient, @Value("${studio.blob.token}") String token) {
            var factory = new JdkClientHttpRequestFactory(blobHttpClient);
            factory.setReadTimeout(Duration.ofSeconds(10));
            var client = RestClient.builder().requestFactory(factory).build();
            return new VercelBlobStrategy(client, token);
        }
    }
}
