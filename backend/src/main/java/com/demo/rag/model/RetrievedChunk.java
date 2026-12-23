package com.demo.rag.model;

/**
 * Fragmento devuelto por la búsqueda vectorial junto con su similitud coseno.
 * similarity = 1 - (embedding <=> query_vector)
 * Valores cercanos a 1.0 indican mayor similitud semántica.
 */
public record RetrievedChunk(
        String docId,
        String titulo,
        int chunkIndex,
        String content,
        double similarity
) {
    public String citation() {
        return docId + "#" + chunkIndex;
    }
}
