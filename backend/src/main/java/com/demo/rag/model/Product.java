package com.demo.rag.model;

import java.math.BigDecimal;

/**
 * Producto electrónico almacenado en la tabla relacional "productos".
 */
public record Product(
        Long id,
        String modelo,
        BigDecimal precio,
        int stock,
        String descripcionBreve
) {
}
