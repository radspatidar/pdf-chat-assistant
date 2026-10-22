package com.pdfchat.service;

import com.pdfchat.dto.SearchRequest;
import com.pdfchat.dto.SearchResponse;
import com.pdfchat.dto.SearchResult;
import com.pdfchat.entity.Document;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.HybridSearchRepository;
import com.pdfchat.repository.HybridSearchRepository.CandidateChunk;
import com.pdfchat.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

/**
 * Orchestrates hybrid search: validates query and document permissions, generates query embedding,
 * retrieves vector and keyword candidate sets from PostgreSQL, and merges them via RRF ranking.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HybridSearchService {

    public static final int CANDIDATE_LIMIT = 20;

    private final EmbeddingService embeddingService;
    private final HybridSearchRepository hybridSearchRepository;
    private final RrfRankingService rrfRankingService;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;

    /**
     * Executes hybrid retrieval combining vector similarity and keyword search.
     *
     * @param request Search request containing query, optional document IDs and limit
     * @param userId  ID of the user performing the search
     * @return SearchResponse with ranked search results and citation metadata
     */
    @Transactional(readOnly = true)
    public SearchResponse search(SearchRequest request, Long userId) {
        if (request == null) {
            throw new IllegalArgumentException("Search request must not be null");
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("A valid user ID is required");
        }

        request.validate();

        // 1. Verify requesting user exists
        if (!userRepository.existsById(userId)) {
            throw new IllegalArgumentException("User not found with id: " + userId);
        }

        // 2. Validate document access rights and completion status if document IDs are specified
        List<Long> documentIds = request.getDocumentIds();
        if (documentIds != null && !documentIds.isEmpty()) {
            for (Long docId : documentIds) {
                Document doc = documentRepository.findById(docId)
                        .orElseThrow(() -> new ResourceNotFoundException("Document not found with id: " + docId));

                // Uniformly throw ResourceNotFoundException to eliminate cross-tenant document enumeration oracles
                if (!doc.getUser().getId().equals(userId)) {
                    log.warn("Access denied: user {} attempted to search document {} owned by user {}",
                            userId, docId, doc.getUser().getId());
                    throw new ResourceNotFoundException("Document not found with id: " + docId);
                }

                if (!"COMPLETED".equalsIgnoreCase(doc.getStatus())) {
                    log.info("Document {} processing is not completed (status: {})", docId, doc.getStatus());
                    throw new IllegalArgumentException("Document " + docId + " processing is not completed (current status: " + doc.getStatus() + ")");
                }
            }
        } else {
            // When documentIds is omitted, verify user has at least one COMPLETED document before embedding & querying
            if (!documentRepository.existsByUserIdAndStatus(userId, "COMPLETED")) {
                log.info("User {} has no COMPLETED documents. Returning empty search response.", userId);
                return SearchResponse.of(request.getQuery(), Collections.emptyList());
            }
        }

        String trimmedQuery = request.getQuery();
        int resultLimit = request.getLimit();

        log.info("Executing hybrid search for userId={}, query='{}', docIds={}, limit={}",
                userId, trimmedQuery, documentIds, resultLimit);

        // 3. Generate query embedding via EmbeddingService (Input type = "query")
        float[] queryVector;
        try {
            List<float[]> embeddings = embeddingService.getEmbeddings(List.of(trimmedQuery), "query");
            if (embeddings == null || embeddings.isEmpty() || embeddings.get(0) == null) {
                throw new IllegalStateException("Embedding service returned empty vector for query");
            }
            queryVector = embeddings.get(0);
        } catch (Exception e) {
            log.error("Failed to generate query embedding for search query: {}", e.getMessage(), e);
            throw new RuntimeException("Embedding service failure during query embedding generation: " + e.getMessage(), e);
        }

        // 4. Retrieve vector candidates (up to 20)
        List<CandidateChunk> vectorCandidates;
        try {
            vectorCandidates = hybridSearchRepository.findVectorCandidates(
                    queryVector, userId, documentIds, CANDIDATE_LIMIT);
            log.debug("Found {} vector candidates for query='{}'", vectorCandidates.size(), trimmedQuery);
        } catch (Exception e) {
            log.error("Vector candidate retrieval failed: {}", e.getMessage(), e);
            throw new RuntimeException("Database error during vector retrieval: " + e.getMessage(), e);
        }

        // 5. Retrieve keyword candidates (up to 20)
        List<CandidateChunk> keywordCandidates;
        try {
            keywordCandidates = hybridSearchRepository.findKeywordCandidates(
                    trimmedQuery, userId, documentIds, CANDIDATE_LIMIT);
            log.debug("Found {} keyword candidates for query='{}'", keywordCandidates.size(), trimmedQuery);
        } catch (Exception e) {
            log.error("Keyword candidate retrieval failed: {}", e.getMessage(), e);
            throw new RuntimeException("Database error during keyword retrieval: " + e.getMessage(), e);
        }

        // 6. If neither branch returned results, return empty response
        if (vectorCandidates.isEmpty() && keywordCandidates.isEmpty()) {
            log.info("Hybrid search returned 0 candidates from both vector and keyword branches");
            return SearchResponse.of(trimmedQuery, Collections.emptyList());
        }

        // 7. Merge candidates with Reciprocal Rank Fusion (k=60)
        List<SearchResult> rankedResults = rrfRankingService.mergeAndRank(
                vectorCandidates, keywordCandidates, resultLimit);

        log.info("Hybrid search completed with {} ranked results for query='{}'",
                rankedResults.size(), trimmedQuery);

        return SearchResponse.of(trimmedQuery, rankedResults);
    }
}
