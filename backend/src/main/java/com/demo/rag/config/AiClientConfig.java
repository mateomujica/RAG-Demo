package com.demo.rag.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Configura un RestClient reutilizable para hablar directamente con la API REST de Gemini.
 * Enviamos la API key en el header "x-goog-api-key" para no exponerla en la URL ni en logs.
 */
@Configuration
public class AiClientConfig {

    @Bean
    public RestClient geminiRestClient(
            @Value("${ai.gemini.base-url}") String baseUrl,
            @Value("${ai.gemini.api-key}") String apiKey
    ) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
