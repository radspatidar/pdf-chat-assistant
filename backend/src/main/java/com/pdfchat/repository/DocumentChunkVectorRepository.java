package com.pdfchat.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentChunkVectorRepository {

    private final JdbcTemplate jdbcTemplate;

    public DocumentChunkVectorRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void updateEmbedding(
            Long chunkId,
            float[] embedding,
            String model,
            int dimensions,
            Integer tokenCount
    ) {
        // Build the PostgreSQL vector string: [0.12, -0.04, ...]
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < embedding.length; i++) {
            sb.append(embedding[i]);
            if (i < embedding.length - 1) {
                sb.append(",");
            }
        }
        sb.append("]");

        String sql = """
                UPDATE document_chunks
                SET embedding = CAST(? AS vector),
                    embedding_model = ?,
                    embedding_dimensions = ?,
                    token_count = COALESCE(?, token_count),
                    embedding_created_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """;

        jdbcTemplate.update(sql, sb.toString(), model, dimensions, tokenCount, chunkId);
    }

    public void updateEmbedding(
            Long chunkId,
            float[] embedding,
            String model,
            int dimensions
    ) {
        updateEmbedding(chunkId, embedding, model, dimensions, null);
    }

    public int countStaleEmbeddings(Long documentId, String expectedModel, int expectedDimensions) {
        String sql = """
                SELECT COUNT(*) FROM document_chunks
                WHERE document_id = ?
                  AND (embedding IS NULL
                       OR embedding_model IS NULL
                       OR embedding_model != ?
                       OR embedding_dimensions != ?)
                """;
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, documentId, expectedModel, expectedDimensions);
        return count != null ? count : 0;
    }

    public java.util.List<Long> findStaleChunkIds(Long documentId, String expectedModel, int expectedDimensions) {
        String sql = """
                SELECT id FROM document_chunks
                WHERE document_id = ?
                  AND (embedding IS NULL
                       OR embedding_model IS NULL
                       OR embedding_model != ?
                       OR embedding_dimensions != ?)
                ORDER BY chunk_index ASC
                """;
        return jdbcTemplate.queryForList(sql, Long.class, documentId, expectedModel, expectedDimensions);
    }
}
