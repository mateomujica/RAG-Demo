package com.demo.rag.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChunkingServiceTest {

    @Test
    void returnsEmptyListForNullOrBlankText() {
        ChunkingService service = new ChunkingService(100, 20);

        assertThat(service.split(null)).isEmpty();
        assertThat(service.split("   \n  ")).isEmpty();
    }

    @Test
    void returnsSingleChunkWhenTextFitsInChunkSize() {
        ChunkingService service = new ChunkingService(100, 20);

        List<String> chunks = service.split("Texto corto de prueba.");

        assertThat(chunks).containsExactly("Texto corto de prueba.");
    }

    @Test
    void splitsLongTextWithOverlapWithoutLosingContent() {
        ChunkingService service = new ChunkingService(50, 15);
        String text = "La arquitectura RAG combina recuperación de documentos relevantes con generación de lenguaje natural usando un LLM.";

        List<String> chunks = service.split(text);

        assertThat(chunks.size()).isGreaterThan(2);
        // Cada chunk respeta el tamaño máximo configurado
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.length()).isLessThanOrEqualTo(50));
        // El chunk 1 debe compartir parte del final del chunk 0 (overlap)
        String tailOfFirst = chunks.get(0).substring(chunks.get(0).length() - 10);
        assertThat(chunks.get(1)).contains(tailOfFirst.trim());
    }

    @Test
    void rejectsInvalidOverlap() {
        assertThatThrownBy(() -> new ChunkingService(100, 100))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ChunkingService(100, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
