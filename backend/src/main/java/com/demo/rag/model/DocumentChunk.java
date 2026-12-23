package com.demo.rag.model;

/**
 * Representa un fragmento (chunk) de un documento listo para guardarse en pgvector.
 */
public record DocumentChunk(
        String docId,
        String titulo,
        int chunkIndex,
        String content,
        float[] embedding
) {
}
