package com.demo.rag.repository;

import com.demo.rag.model.Product;
import com.demo.rag.model.RetrievedProduct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * Acceso SQL directo a las tablas "productos" y "producto_embeddings".
 */
@Repository
public class ProductRepository {

    private static final RowMapper<Product> PRODUCT_MAPPER = (rs, rowNum) -> new Product(
            rs.getLong("id"),
            rs.getString("modelo"),
            rs.getBigDecimal("precio"),
            rs.getInt("stock"),
            rs.getString("descripcion_breve")
    );

    private static final RowMapper<RetrievedProduct> RETRIEVED_PRODUCT_MAPPER = (rs, rowNum) -> new RetrievedProduct(
            rs.getLong("id"),
            rs.getString("modelo"),
            rs.getBigDecimal("precio"),
            rs.getInt("stock"),
            rs.getString("descripcion_breve"),
            rs.getDouble("similarity")
    );

    private final JdbcTemplate jdbcTemplate;

    public ProductRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long upsertProduct(String modelo, BigDecimal precio, int stock, String descripcionBreve) {
        String sql = """
                INSERT INTO productos (modelo, precio, stock, descripcion_breve)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (modelo) DO UPDATE
                SET precio = EXCLUDED.precio,
                    stock = EXCLUDED.stock,
                    descripcion_breve = EXCLUDED.descripcion_breve
                RETURNING id
                """;
        return jdbcTemplate.queryForObject(sql, Long.class, modelo, precio, stock, descripcionBreve);
    }

    public void saveEmbedding(Long productoId, String textoIndexado, float[] embedding) {
        String sql = """
                INSERT INTO producto_embeddings (producto_id, texto_indexado, embedding)
                VALUES (?, ?, ?::vector)
                ON CONFLICT (producto_id) DO UPDATE
                SET texto_indexado = EXCLUDED.texto_indexado,
                    embedding = EXCLUDED.embedding
                """;
        jdbcTemplate.update(sql, productoId, textoIndexado, toVectorLiteral(embedding));
    }

    public List<RetrievedProduct> findTopKSimilar(float[] queryEmbedding, int topK) {
        String vectorLiteral = toVectorLiteral(queryEmbedding);
        String sql = """
                SELECT p.id,
                       p.modelo,
                       p.precio,
                       p.stock,
                       p.descripcion_breve,
                       1 - (pe.embedding <=> ?::vector) AS similarity
                FROM producto_embeddings pe
                JOIN productos p ON p.id = pe.producto_id
                ORDER BY pe.embedding <=> ?::vector
                LIMIT ?
                """;
        return jdbcTemplate.query(sql, RETRIEVED_PRODUCT_MAPPER, vectorLiteral, vectorLiteral, topK);
    }

    public List<Product> findCheapest(int limit) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos ORDER BY precio ASC LIMIT ?",
                PRODUCT_MAPPER,
                limit
        );
    }

    public List<Product> findMostExpensive(int limit) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos ORDER BY precio DESC LIMIT ?",
                PRODUCT_MAPPER,
                limit
        );
    }

    public List<Product> findOutOfStock() {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock = 0 ORDER BY modelo",
                PRODUCT_MAPPER
        );
    }

    public List<Product> findStockBelow(int maxStock) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock < ? ORDER BY stock ASC, modelo",
                PRODUCT_MAPPER,
                maxStock
        );
    }

    public List<Product> findStockAbove(int minStock) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock > ? ORDER BY stock DESC, modelo",
                PRODUCT_MAPPER,
                minStock
        );
    }

    public List<Product> findPriceBelow(BigDecimal maxPrice) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE precio <= ? ORDER BY precio ASC",
                PRODUCT_MAPPER,
                maxPrice
        );
    }

    public List<Product> findPriceAbove(BigDecimal minPrice) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE precio >= ? ORDER BY precio ASC",
                PRODUCT_MAPPER,
                minPrice
        );
    }

    public List<Product> findAll() {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos ORDER BY id ASC",
                PRODUCT_MAPPER
        );
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM productos", Integer.class);
        return count != null ? count : 0;
    }

    public List<Product> findByModelKeyword(String keyword) {
        return jdbcTemplate.query(
                "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE LOWER(modelo) LIKE LOWER(?) ORDER BY id ASC",
                PRODUCT_MAPPER,
                "%" + keyword + "%"
        );
    }

    private String toVectorLiteral(float[] embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(embedding[i]);
        }
        sb.append(']');
        return sb.toString();
    }
}
