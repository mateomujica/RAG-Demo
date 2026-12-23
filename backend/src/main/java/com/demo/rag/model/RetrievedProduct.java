package com.demo.rag.model;

import java.math.BigDecimal;

/**
 * Producto devuelto por búsqueda vectorial (pgvector) o consulta SQL directa.
 * Cuando proviene de SQL directo, similarity es null.
 */
public record RetrievedProduct(
        Long id,
        String modelo,
        BigDecimal precio,
        int stock,
        String descripcionBreve,
        Double similarity
) {
}
