package com.demo.rag.service;

import com.demo.rag.model.DocumentChunk;
import com.demo.rag.repository.ChunkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Orquesta el pipeline de ingesta lineal:
 * texto limpio -> chunking -> embedding por chunk -> guardado en PostgreSQL (pgvector).
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final ChunkingService chunkingService;
    private final EmbeddingClient embeddingClient;
    private final ChunkRepository chunkRepository;

    public IngestionService(
            ChunkingService chunkingService,
            EmbeddingClient embeddingClient,
            ChunkRepository chunkRepository
    ) {
        this.chunkingService = chunkingService;
        this.embeddingClient = embeddingClient;
        this.chunkRepository = chunkRepository;
    }

    /**
     * Lee un documento de texto/Markdown desde disco y lo ingesta en pgvector.
     */
    @Transactional
    public int ingestFile(String docId, String titulo, Path filePath) throws IOException {
        Path resolved = filePath;
        if (!Files.exists(resolved) && !resolved.isAbsolute()) {
            Path parentFallback = Path.of("..").resolve(resolved);
            if (Files.exists(parentFallback)) {
                resolved = parentFallback;
            }
        }
        String content = Files.readString(resolved, StandardCharsets.UTF_8);
        return ingestText(docId, titulo, content);
    }

    /**
     * Reemplaza los chunks previos del mismo docId e inserta los nuevos con sus embeddings.
     */
    @Transactional
    public int ingestText(String docId, String titulo, String content) {
        List<String> chunks = chunkingService.split(content);
        if (chunks.isEmpty()) {
            log.warn("Documento {} vacío o sin texto útil; no se guardaron chunks.", docId);
            return 0;
        }

        int deleted = chunkRepository.deleteByDocId(docId);
        if (deleted > 0) {
            log.info("Se eliminaron {} chunks previos del documento {}", deleted, docId);
        }

        for (int i = 0; i < chunks.size(); i++) {
            String chunkText = chunks.get(i);
            float[] embedding = embeddingClient.embedDocument(chunkText);

            DocumentChunk documentChunk = new DocumentChunk(
                    docId,
                    titulo,
                    i,
                    chunkText,
                    embedding
            );
            chunkRepository.save(documentChunk);
        }

        log.info("Ingesta completa para doc_id={} ('{}'): {} chunks guardados.", docId, titulo, chunks.size());
        return chunks.size();
    }
}
