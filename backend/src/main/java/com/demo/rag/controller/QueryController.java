package com.demo.rag.controller;

import com.demo.rag.model.QueryResponse;
import com.demo.rag.service.RagService;
import com.demo.rag.service.RagService.QueryMode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/query")
public class QueryController {

    private final RagService ragService;

    public QueryController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping
    public ResponseEntity<QueryResponse> query(@RequestBody QueryRequest request) {
        if (request.question() == null || request.question().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        QueryMode mode = parseMode(request.mode());
        QueryResponse response = ragService.ask(request.question(), mode);
        return ResponseEntity.ok(response);
    }

    private QueryMode parseMode(String rawMode) {
        if (rawMode == null || rawMode.isBlank()) {
            return QueryMode.AUTO;
        }
        try {
            return QueryMode.valueOf(rawMode.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return QueryMode.AUTO;
        }
    }

    public record QueryRequest(String question, String mode) {
    }
}
