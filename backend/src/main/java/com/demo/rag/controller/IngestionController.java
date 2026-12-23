package com.demo.rag.controller;

import com.demo.rag.service.IngestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Path;

@RestController
@RequestMapping("/api/documents")
public class IngestionController {

    private final IngestionService ingestionService;

    public IngestionController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    /**
     * Ingesta un documento enviando el texto directo en JSON.
     */
    @PostMapping("/ingest")
    public ResponseEntity<IngestResponse> ingestText(@RequestBody IngestTextRequest request) {
        if (request.docId() == null || request.docId().isBlank()
                || request.titulo() == null || request.titulo().isBlank()
                || request.content() == null || request.content().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        int chunksSaved = ingestionService.ingestText(
                request.docId(),
                request.titulo(),
                request.content()
        );
        return ResponseEntity.ok(new IngestResponse(request.docId(), chunksSaved));
    }

    /**
     * Ingesta un archivo limpio (.md / .txt) ubicado en disco (por ejemplo: "docs/politica-vacaciones.md").
     */
    @PostMapping("/ingest-file")
    public ResponseEntity<IngestResponse> ingestFile(@RequestBody IngestFileRequest request) throws IOException {
        if (request.docId() == null || request.docId().isBlank()
                || request.titulo() == null || request.titulo().isBlank()
                || request.path() == null || request.path().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        int chunksSaved = ingestionService.ingestFile(
                request.docId(),
                request.titulo(),
                Path.of(request.path())
        );
        return ResponseEntity.ok(new IngestResponse(request.docId(), chunksSaved));
    }

    public record IngestTextRequest(String docId, String titulo, String content) {
    }

    public record IngestFileRequest(String docId, String titulo, String path) {
    }

    public record IngestResponse(String docId, int chunksSaved) {
    }
}
