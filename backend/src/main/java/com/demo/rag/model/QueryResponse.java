package com.demo.rag.model;

import java.util.List;

/**
 * Respuesta unificada del pipeline: indica qué ruta tomó el sistema
 * (SQL_DIRECT, PRODUCTS_RAG o DOCUMENTS_RAG), la consulta SQL si aplicó,
 * y los fragmentos o productos recuperados para auditar la respuesta.
 */
public record QueryResponse(
        String question,
        String answer,
        boolean answeredFromContext,
        String route,
        String sqlExecuted,
        List<RetrievedChunk> chunks,
        List<RetrievedProduct> products
) {
}
