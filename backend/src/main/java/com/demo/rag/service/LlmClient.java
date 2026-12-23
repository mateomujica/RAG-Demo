package com.demo.rag.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Cliente HTTP explícito para generar texto con Gemini API (generateContent).
 * Usa temperature 0.0 (determinista) para que el modelo sea estrictamente fiel
 * al contexto recuperado y no improvise ni invente datos.
 */
@Service
public class LlmClient {

    private final RestClient restClient;
    private final String chatModel;
    private final String apiKey;

    public LlmClient(
            RestClient geminiRestClient,
            @Value("${ai.gemini.chat-model}") String chatModel,
            @Value("${ai.gemini.api-key}") String apiKey
    ) {
        this.restClient = geminiRestClient;
        this.chatModel = chatModel;
        this.apiKey = apiKey;
    }

    public String generate(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Falta configurar la variable de entorno GEMINI_API_KEY."
            );
        }

        GenerateRequest request = new GenerateRequest(
                List.of(new Content(List.of(new Part(prompt)))),
                new GenerationConfig(0.0)
        );

        GenerateResponse response = restClient.post()
                .uri("/models/{model}:generateContent", chatModel)
                .body(request)
                .retrieve()
                .body(GenerateResponse.class);

        if (response == null
                || response.candidates() == null
                || response.candidates().isEmpty()
                || response.candidates().get(0).content() == null
                || response.candidates().get(0).content().parts() == null
                || response.candidates().get(0).content().parts().isEmpty()) {
            throw new IllegalStateException("Gemini devolvió una respuesta vacía.");
        }

        return response.candidates().get(0).content().parts().get(0).text();
    }

    // DTOs internos que reflejan el JSON exacto de la API REST de Gemini
    private record GenerateRequest(
            List<Content> contents,
            GenerationConfig generationConfig
    ) {
    }

    private record GenerationConfig(double temperature) {
    }

    private record Content(List<Part> parts) {
    }

    private record Part(String text) {
    }

    private record GenerateResponse(List<Candidate> candidates) {
    }

    private record Candidate(Content content) {
    }
}
