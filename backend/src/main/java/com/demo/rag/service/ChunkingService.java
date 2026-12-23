package com.demo.rag.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Divide texto plano en fragmentos (chunks) con tamaño fijo y solapamiento (overlap).
 *
 * - chunkSize: cantidad aproximada de caracteres por chunk.
 * - overlap: cantidad de caracteres que se repiten entre el final de un chunk
 *   y el inicio del siguiente para no perder contexto en las fronteras.
 */
@Service
public class ChunkingService {

    private final int chunkSize;
    private final int overlap;

    public ChunkingService(
            @Value("${rag.chunking.size:600}") int chunkSize,
            @Value("${rag.chunking.overlap:100}") int overlap
    ) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("rag.chunking.size debe ser mayor a 0");
        }
        if (overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException(
                    "rag.chunking.overlap debe ser >= 0 y menor que rag.chunking.size"
            );
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public List<String> split(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        String normalized = text.replace("\r\n", "\n").trim();
        if (normalized.length() <= chunkSize) {
            return List.of(normalized);
        }

        List<String> chunks = new ArrayList<>();
        int start = 0;

        while (start < normalized.length()) {
            int end = Math.min(start + chunkSize, normalized.length());

            // Si no llegamos al final, intentamos retroceder hasta un espacio/salto de línea
            // para no cortar una palabra por la mitad.
            if (end < normalized.length()) {
                int lastWhitespace = findLastWhitespace(normalized, start, end);
                if (lastWhitespace > start + overlap) {
                    end = lastWhitespace;
                }
            }

            String chunk = normalized.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }

            if (end >= normalized.length()) {
                break;
            }

            // Retrocedemos "overlap" caracteres para el próximo chunk, garantizando avance real.
            int nextStart = end - overlap;
            start = Math.max(nextStart, start + 1);
        }

        return chunks;
    }

    private int findLastWhitespace(String text, int start, int end) {
        for (int i = end - 1; i > start; i--) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
