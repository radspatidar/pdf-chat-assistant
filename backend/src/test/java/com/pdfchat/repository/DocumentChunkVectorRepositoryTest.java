package com.pdfchat.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class DocumentChunkVectorRepositoryTest {

    @Autowired
    private DocumentChunkVectorRepository vectorRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String EXPECTED_MODEL = "intfloat/multilingual-e5-small";
    private static final int EXPECTED_DIMENSIONS = 384;

    private float[] createDummyVector(int dimensions) {
        float[] vector = new float[dimensions];
        for (int i = 0; i < dimensions; i++) {
            vector[i] = 0.01f * (i % 10);
        }
        return vector;
    }

    @Test
    @DisplayName("Should successfully store 384-dimensional vector, metadata and detect stale vectors in PostgreSQL pgvector")
    void shouldStoreVectorAndMetadataAccurately() {
        // 1. Insert a temporary user
        Long userId = jdbcTemplate.queryForObject("""
                INSERT INTO users (name, email, password_hash, role)
                VALUES ('Vector Test User', 'vector_test@pdfchat.com', 'hash', 'USER')
                RETURNING id
                """, Long.class);
        assertThat(userId).isNotNull();

        // 2. Insert a temporary document
        Long docId = jdbcTemplate.queryForObject("""
                INSERT INTO documents (user_id, original_filename, status)
                VALUES (?, 'vector_test.pdf', 'PROCESSING')
                RETURNING id
                """, Long.class, userId);
        assertThat(docId).isNotNull();

        // 3. Insert an un-embedded chunk
        Long chunkId = jdbcTemplate.queryForObject("""
                INSERT INTO document_chunks (document_id, chunk_index, content, page_number)
                VALUES (?, 0, 'This is a sample chunk to test pgvector integration.', 1)
                RETURNING id
                """, Long.class, docId);
        assertThat(chunkId).isNotNull();

        // 4. Verify chunk is considered stale initially (embedding is null)
        int initialStaleCount = vectorRepository.countStaleEmbeddings(docId, EXPECTED_MODEL, EXPECTED_DIMENSIONS);
        assertThat(initialStaleCount).isEqualTo(1);

        List<Long> staleIds = vectorRepository.findStaleChunkIds(docId, EXPECTED_MODEL, EXPECTED_DIMENSIONS);
        assertThat(staleIds).containsExactly(chunkId);

        // 5. Update embedding with 384 dimensions
        float[] testVector = createDummyVector(EXPECTED_DIMENSIONS);
        vectorRepository.updateEmbedding(chunkId, testVector, EXPECTED_MODEL, EXPECTED_DIMENSIONS, 25);

        // 6. Verify pgvector stored vector and metadata in PostgreSQL
        String verifySql = """
                SELECT embedding_model, embedding_dimensions, token_count,
                       (embedding IS NOT NULL) AS has_vector
                FROM document_chunks
                WHERE id = ?
                """;
        jdbcTemplate.query(verifySql, rs -> {
            assertThat(rs.getString("embedding_model")).isEqualTo(EXPECTED_MODEL);
            assertThat(rs.getInt("embedding_dimensions")).isEqualTo(EXPECTED_DIMENSIONS);
            assertThat(rs.getInt("token_count")).isEqualTo(25);
            assertThat(rs.getBoolean("has_vector")).isTrue();
        }, chunkId);

        // 7. Verify cosine distance operator (<=>) executes properly on the HNSW index
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < testVector.length; i++) {
            sb.append(testVector[i]);
            if (i < testVector.length - 1) sb.append(",");
        }
        sb.append("]");

        Double distance = jdbcTemplate.queryForObject(
                "SELECT embedding <=> CAST(? AS vector) FROM document_chunks WHERE id = ?",
                Double.class,
                sb.toString(),
                chunkId
        );
        assertThat(distance).isNotNull();
        assertThat(distance).isLessThan(0.001); // Distance to self should be effectively 0

        // 8. Verify stale count is now 0 for the matching model and dimensions
        int afterUpdateStaleCount = vectorRepository.countStaleEmbeddings(docId, EXPECTED_MODEL, EXPECTED_DIMENSIONS);
        assertThat(afterUpdateStaleCount).isEqualTo(0);

        // 9. If queried with different model or dimension, it should detect as stale
        int mismatchedModelCount = vectorRepository.countStaleEmbeddings(docId, "other-model", EXPECTED_DIMENSIONS);
        assertThat(mismatchedModelCount).isEqualTo(1);

        int mismatchedDimCount = vectorRepository.countStaleEmbeddings(docId, EXPECTED_MODEL, 768);
        assertThat(mismatchedDimCount).isEqualTo(1);
    }
}
