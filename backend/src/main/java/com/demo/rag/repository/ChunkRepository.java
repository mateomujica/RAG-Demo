package com.demo.rag.repository;

import com.demo.rag.model.DocumentChunk;
import com.demo.rag.model.RetrievedChunk;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Capa de acceso a datos con SQL explícito sobre PostgreSQL + pgvector.
 * Evita JPA/Hibernate para que cada operación vectorial sea visible y fácil de entender.
 */
@Repository
public class ChunkRepository {

    private final JdbcTemplate jdbcTemplate;

    public ChunkRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Elimina todos los chunks previos de un documento (útil para re-ingestar sin duplicados).
     */
    public int deleteByDocId(String docId) {
        return jdbcTemplate.update(
                "DELETE FROM document_chunks WHERE doc_id = ?",
                docId
        );
    }

    /**
     * Inserta un chunk con su vector de embedding.
     * pgvector acepta el formato literal "[0.12,-0.03,...]" casteado a ::vector.
     */
    public void save(DocumentChunk chunk) {
        String sql = """
                INSERT INTO document_chunks (doc_id, titulo, chunk_index, content, embedding)
                VALUES (?, ?, ?, ?, ?::vector)
                """;

        jdbcTemplate.update(
                sql,
                chunk.docId(),
                chunk.titulo(),
                chunk.chunkIndex(),
                chunk.content(),
                toVectorLiteral(chunk.embedding())
        );
    }

    /**
     * Busca los top-k chunks más cercanos usando distancia coseno (<=>).
     *
     * Importante: devuelve TODOS los top-k sin filtrar por umbral acá.
     * El filtrado por min-similarity se hace en RagService para poder ver e
     * inspeccionar los scores reales incluso cuando una pregunta queda fuera de dominio.
     */
    public List<RetrievedChunk> findTopKSimilar(float[] queryEmbedding, int topK) {
        String vectorLiteral = toVectorLiteral(queryEmbedding);

        String sql = """
                SELECT doc_id,
                       titulo,
                       chunk_index,
                       content,
                       1 - (embedding <=> ?::vector) AS similarity
                FROM document_chunks
                ORDER BY embedding <=> ?::vector
                LIMIT ?
                """;

        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new RetrievedChunk(
                        rs.getString("doc_id"),
                        rs.getString("titulo"),
                        rs.getInt("chunk_index"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                vectorLiteral,
                vectorLiteral,
                topK
        );
    }

    /**
     * Convierte float[] a formato de texto esperado por pgvector: "[v1,v2,v3,...]".
     */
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
