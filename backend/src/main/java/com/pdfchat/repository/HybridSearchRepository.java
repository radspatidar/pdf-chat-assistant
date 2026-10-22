package com.pdfchat.repository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Executes native PostgreSQL vector similarity (pgvector HNSW) and keyword candidate (tsvector GIN)
 * queries for hybrid search. Enforces tenant ownership, completed status, and model metadata filters.
 */
@Slf4j
@Repository
public class HybridSearchRepository {

    private final JdbcTemplate jdbcTemplate;
    private final String expectedModel;
    private final int expectedDimensions;

    public HybridSearchRepository(
            JdbcTemplate jdbcTemplate,
            @Value("${embedding.model:intfloat/multilingual-e5-small}") String expectedModel,
            @Value("${embedding.dimensions:384}") int expectedDimensions
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.expectedModel = expectedModel;
        this.expectedDimensions = expectedDimensions;
    }

    public record CandidateChunk(
            Long chunkId,
            Long documentId,
            String filename,
            Integer pageNumber,
            Integer chunkIndex,
            String content,
            Double score
    ) {}

    /**
     * Retrieves the top vector nearest-neighbor candidates using cosine distance (<=>).
     *
     * @param queryVector   384-dimensional dense vector representing the search query
     * @param userId        Owner of the documents
     * @param documentIds   Optional list of document IDs to restrict the search
     * @param limit         Maximum candidates to retrieve (e.g., 20)
     * @return List of top vector candidate chunks ordered by distance ascending
     */
    public List<CandidateChunk> findVectorCandidates(
            float[] queryVector,
            Long userId,
            List<Long> documentIds,
            int limit
    ) {
        String vecLiteral = formatVector(queryVector);

        StringBuilder sql = new StringBuilder("""
                SELECT
                    c.id AS chunk_id,
                    c.document_id,
                    d.original_filename,
                    c.page_number,
                    c.chunk_index,
                    c.content,
                    (c.embedding <=> CAST(? AS vector)) AS distance
                FROM document_chunks c
                JOIN documents d ON c.document_id = d.id
                WHERE d.user_id = ?
                  AND d.status = 'COMPLETED'
                  AND c.embedding IS NOT NULL
                  AND c.embedding_model = ?
                  AND c.embedding_dimensions = ?
                """);

        List<Object> args = new ArrayList<>();
        args.add(vecLiteral);
        args.add(userId);
        args.add(expectedModel);
        args.add(expectedDimensions);

        if (documentIds != null && !documentIds.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(documentIds.size(), "?"));
            sql.append(" AND c.document_id IN (").append(placeholders).append(")");
            args.addAll(documentIds);
        }

        sql.append("""
                 ORDER BY (c.embedding <=> CAST(? AS vector)) ASC, c.id ASC
                 LIMIT ?
                """);
        args.add(vecLiteral);
        args.add(limit);

        RowMapper<CandidateChunk> mapper = (rs, rowNum) -> new CandidateChunk(
                rs.getLong("chunk_id"),
                rs.getLong("document_id"),
                rs.getString("original_filename"),
                rs.getObject("page_number", Integer.class),
                rs.getInt("chunk_index"),
                rs.getString("content"),
                rs.getDouble("distance")
        );

        return jdbcTemplate.query(sql.toString(), mapper, args.toArray());
    }

    /**
     * Retrieves the top keyword candidates using PostgreSQL full-text search (tsvector & ts_rank_cd).
     *
     * @param queryText     The raw user search query
     * @param userId        Owner of the documents
     * @param documentIds   Optional list of document IDs to restrict the search
     * @param limit         Maximum candidates to retrieve (e.g., 20)
     * @return List of top keyword candidate chunks ordered by ts_rank_cd descending
     */
    public List<CandidateChunk> findKeywordCandidates(
            String queryText,
            Long userId,
            List<Long> documentIds,
            int limit
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT
                    c.id AS chunk_id,
                    c.document_id,
                    d.original_filename,
                    c.page_number,
                    c.chunk_index,
                    c.content,
                    ts_rank_cd(c.search_vector, plainto_tsquery('simple', ?)) AS rank_score
                FROM document_chunks c
                JOIN documents d ON c.document_id = d.id
                WHERE d.user_id = ?
                  AND d.status = 'COMPLETED'
                  AND c.embedding IS NOT NULL
                  AND c.embedding_model = ?
                  AND c.embedding_dimensions = ?
                  AND c.search_vector @@ plainto_tsquery('simple', ?)
                """);

        List<Object> args = new ArrayList<>();
        args.add(queryText);
        args.add(userId);
        args.add(expectedModel);
        args.add(expectedDimensions);
        args.add(queryText);

        if (documentIds != null && !documentIds.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(documentIds.size(), "?"));
            sql.append(" AND c.document_id IN (").append(placeholders).append(")");
            args.addAll(documentIds);
        }

        sql.append("""
                 ORDER BY rank_score DESC, c.id ASC
                 LIMIT ?
                """);
        args.add(limit);

        RowMapper<CandidateChunk> mapper = (rs, rowNum) -> new CandidateChunk(
                rs.getLong("chunk_id"),
                rs.getLong("document_id"),
                rs.getString("original_filename"),
                rs.getObject("page_number", Integer.class),
                rs.getInt("chunk_index"),
                rs.getString("content"),
                rs.getDouble("rank_score")
        );

        return jdbcTemplate.query(sql.toString(), mapper, args.toArray());
    }

    private static String formatVector(float[] vector) {
        if (vector == null || vector.length == 0) {
            throw new IllegalArgumentException("Query vector must not be null or empty");
        }
        StringBuilder sb = new StringBuilder(vector.length * 9 + 2);
        sb.append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(vector[i]);
        }
        sb.append(']');
        return sb.toString();
    }
}
