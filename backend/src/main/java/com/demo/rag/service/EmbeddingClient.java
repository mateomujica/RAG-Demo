package com.demo.rag.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Cliente HTTP explícito para generar embeddings con Gemini API (embedContent).
 *
 * Distingue el "taskType":
 * - RETRIEVAL_DOCUMENT al indexar chunks de documentos.
 * - RETRIEVAL_QUERY al vectorizar la pregunta del usuario.
 */
@Service
public class EmbeddingClient {

    private final RestClient restClient;
    private final String embeddingModel;
    private final int dimensions;
    private final String apiKey;

    public EmbeddingClient(
            RestClient geminiRestClient,
            @Value("${ai.gemini.embedding-model}") String embeddingModel,
            @Value("${ai.gemini.embedding-dimensions}") int dimensions,
            @Value("${ai.gemini.api-key}") String apiKey
    ) {
        this.restClient = geminiRestClient;
        this.embeddingModel = embeddingModel;
        this.dimensions = dimensions;
        this.apiKey = apiKey;
    }

    public float[] embedDocument(String text) {
        return embed(text, "RETRIEVAL_DOCUMENT");
    }

    public float[] embedQuery(String text) {
        return embed(text, "RETRIEVAL_QUERY");
    }

    private float[] embed(String text, String taskType) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Falta configurar la variable de entorno GEMINI_API_KEY."
            );
        }

        EmbedRequest request = new EmbedRequest(
                "models/" + embeddingModel,
                new Content(List.of(new Part(text))),
                taskType,
                dimensions
        );

        EmbedResponse response = restClient.post()
                .uri("/models/{model}:embedContent", embeddingModel)
                .body(request)
                .retrieve()
                .body(EmbedResponse.class);

        if (response == null || response.embedding() == null || response.embedding().values() == null) {
            throw new IllegalStateException("Gemini devolvió una respuesta de embedding vacía.");
        }

        List<Double> values = response.embedding().values();
        float[] vector = new float[values.size()];
        for (int i = 0; i < values.size(); i++) {
            vector[i] = values.get(i).floatValue();
        }
        return vector;
    }

    // DTOs internos que reflejan el JSON exacto de la API REST de Gemini
    private record EmbedRequest(
            String model,
            Content content,
            String taskType,
            int outputDimensionality
    ) {
    }

    private record Content(List<Part> parts) {
    }

    private record Part(String text) {
    }

    private record EmbedResponse(EmbeddingValues embedding) {
    }

    private record EmbeddingValues(List<Double> values) {
    }
}
