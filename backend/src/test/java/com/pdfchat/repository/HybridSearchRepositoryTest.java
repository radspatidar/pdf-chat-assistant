package com.pdfchat.repository;

import com.pdfchat.repository.HybridSearchRepository.CandidateChunk;
import org.junit.jupiter.api.BeforeEach;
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
class HybridSearchRepositoryTest {

    @Autowired
    private HybridSearchRepository hybridSearchRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long user1Id;
    private Long user2Id;
    private Long doc1Id;
    private Long doc2ProcessingId;
    private Long doc3User2Id;
    private Long chunk1Id;
    private Long chunk2Id;

    private static final String MODEL = "intfloat/multilingual-e5-small";
    private static final int DIMS = 384;

    private String createVectorLiteral(float firstVal) {
        StringBuilder sb = new StringBuilder(DIMS * 8 + 2);
        sb.append('[');
        for (int i = 0; i < DIMS; i++) {
            if (i > 0) sb.append(',');
            sb.append(i == 0 ? firstVal : 0.01f);
        }
        sb.append(']');
        return sb.toString();
    }

    private float[] createQueryVector(float firstVal) {
        float[] v = new float[DIMS];
        v[0] = firstVal;
        for (int i = 1; i < DIMS; i++) {
            v[i] = 0.01f;
        }
        return v;
    }

    @BeforeEach
    void setUpTestData() {
        // 1. Create User 1 and User 2
        user1Id = jdbcTemplate.queryForObject("""
                INSERT INTO users (name, email, password_hash, role)
                VALUES ('Search Test User 1', 'search_user1@test.com', 'hash', 'USER')
                RETURNING id
                """, Long.class);

        user2Id = jdbcTemplate.queryForObject("""
                INSERT INTO users (name, email, password_hash, role)
                VALUES ('Search Test User 2', 'search_user2@test.com', 'hash', 'USER')
                RETURNING id
                """, Long.class);

        // 2. Documents
        // Doc 1: User 1, COMPLETED
        doc1Id = jdbcTemplate.queryForObject("""
                INSERT INTO documents (user_id, original_filename, status)
                VALUES (?, 'user1_doc.pdf', 'COMPLETED')
                RETURNING id
                """, Long.class, user1Id);

        // Doc 2: User 1, PROCESSING (incomplete)
        doc2ProcessingId = jdbcTemplate.queryForObject("""
                INSERT INTO documents (user_id, original_filename, status)
                VALUES (?, 'user1_processing.pdf', 'PROCESSING')
                RETURNING id
                """, Long.class, user1Id);

        // Doc 3: User 2, COMPLETED (owned by different user)
        doc3User2Id = jdbcTemplate.queryForObject("""
                INSERT INTO documents (user_id, original_filename, status)
                VALUES (?, 'user2_doc.pdf', 'COMPLETED')
                RETURNING id
                """, Long.class, user2Id);

        // 3. Chunks in Doc 1 (Valid)
        chunk1Id = jdbcTemplate.queryForObject("""
                INSERT INTO document_chunks (document_id, chunk_index, content, page_number, embedding, embedding_model, embedding_dimensions)
                VALUES (?, 0, 'Spring Boot provides dependency injection and microservices support.', 1, CAST(? AS vector), ?, ?)
                RETURNING id
                """, Long.class, doc1Id, createVectorLiteral(0.9f), MODEL, DIMS);

        chunk2Id = jdbcTemplate.queryForObject("""
                INSERT INTO document_chunks (document_id, chunk_index, content, page_number, embedding, embedding_model, embedding_dimensions)
                VALUES (?, 1, 'PostgreSQL database stores relational tables with ACID transactions.', 2, CAST(? AS vector), ?, ?)
                RETURNING id
                """, Long.class, doc1Id, createVectorLiteral(0.1f), MODEL, DIMS);

        // 4. Chunk in Doc 2 (Incomplete document)
        jdbcTemplate.execute(String.format("""
                INSERT INTO document_chunks (document_id, chunk_index, content, page_number, embedding, embedding_model, embedding_dimensions)
                VALUES (%d, 0, 'Spring Boot unfinished data.', 1, CAST('%s' AS vector), '%s', %d)
                """, doc2ProcessingId, createVectorLiteral(0.95f), MODEL, DIMS));

        // 5. Chunk in Doc 3 (User 2 document)
        jdbcTemplate.execute(String.format("""
                INSERT INTO document_chunks (document_id, chunk_index, content, page_number, embedding, embedding_model, embedding_dimensions)
                VALUES (%d, 0, 'Spring Boot from user 2 secrets.', 1, CAST('%s' AS vector), '%s', %d)
                """, doc3User2Id, createVectorLiteral(0.99f), MODEL, DIMS));

        // 6. Chunk in Doc 1 with stale model (should be ignored)
        jdbcTemplate.execute(String.format("""
                INSERT INTO document_chunks (document_id, chunk_index, content, page_number, embedding, embedding_model, embedding_dimensions)
                VALUES (%d, 2, 'Spring Boot with stale model.', 3, CAST('%s' AS vector), 'old-model-xyz', %d)
                """, doc1Id, createVectorLiteral(0.9f), DIMS));
    }

    @Test
    @DisplayName("Vector search should retrieve nearest candidates while respecting user, status, and model filters")
    void testVectorCandidateRetrieval() {
        float[] queryVec = createQueryVector(0.9f);

        List<CandidateChunk> candidates = hybridSearchRepository.findVectorCandidates(
                queryVec, user1Id, null, 10);

        // Must return only chunks from Doc 1 (owned by user 1, COMPLETED, matching model)
        assertThat(candidates).isNotEmpty();
        assertThat(candidates).extracting(CandidateChunk::chunkId)
                .contains(chunk1Id, chunk2Id);

        // Must NOT contain chunks from user2, nor processing document, nor stale model
        for (CandidateChunk c : candidates) {
            assertThat(c.documentId()).isEqualTo(doc1Id);
        }

        // Chunk 1 has vector firstVal=0.9, exactly matching queryVec firstVal=0.9 -> lowest distance
        assertThat(candidates.get(0).chunkId()).isEqualTo(chunk1Id);
        assertThat(candidates.get(0).score()).isLessThan(candidates.get(1).score());
    }

    @Test
    @DisplayName("Keyword search should retrieve text matches using tsvector while respecting all filters")
    void testKeywordCandidateRetrieval() {
        List<CandidateChunk> candidates = hybridSearchRepository.findKeywordCandidates(
                "microservices", user1Id, null, 10);

        assertThat(candidates).hasSize(1);
        CandidateChunk top = candidates.get(0);
        assertThat(top.chunkId()).isEqualTo(chunk1Id);
        assertThat(top.documentId()).isEqualTo(doc1Id);
        assertThat(top.pageNumber()).isEqualTo(1);
        assertThat(top.content()).contains("microservices");
        assertThat(top.score()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("Search should respect explicit document ID filter")
    void testDocumentIdFilter() {
        // Restricting search to non-existent or other document ID should return empty
        List<CandidateChunk> vectorCandidates = hybridSearchRepository.findVectorCandidates(
                createQueryVector(0.9f), user1Id, List.of(999999L), 10);
        assertThat(vectorCandidates).isEmpty();

        List<CandidateChunk> keywordCandidates = hybridSearchRepository.findKeywordCandidates(
                "Spring Boot", user1Id, List.of(999999L), 10);
        assertThat(keywordCandidates).isEmpty();

        // Restricting search to doc1Id should return candidates
        List<CandidateChunk> doc1VectorCandidates = hybridSearchRepository.findVectorCandidates(
                createQueryVector(0.9f), user1Id, List.of(doc1Id), 10);
        assertThat(doc1VectorCandidates).isNotEmpty();
        assertThat(doc1VectorCandidates.get(0).documentId()).isEqualTo(doc1Id);
    }
}
