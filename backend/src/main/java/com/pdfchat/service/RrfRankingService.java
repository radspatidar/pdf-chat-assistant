package com.pdfchat.service;

import com.pdfchat.dto.SearchResult;
import com.pdfchat.repository.HybridSearchRepository.CandidateChunk;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Combines ranked candidate lists from vector similarity and keyword full-text search
 * using Reciprocal Rank Fusion (RRF) with constant k=60.
 */
@Service
public class RrfRankingService {

    public static final double RRF_K = 60.0;

    /**
     * Merges vector and keyword candidate lists by chunk ID using the formula:
     * score(d) = sum_{r in {vector, keyword}} (1.0 / (60.0 + rank_r(d)))
     *
     * @param vectorCandidates  Candidate chunks from vector search, ordered by distance ASC (0-indexed = rank 1)
     * @param keywordCandidates Candidate chunks from keyword search, ordered by ts_rank_cd DESC (0-indexed = rank 1)
     * @param limit             Maximum number of ranked results to return
     * @return Sorted list of SearchResult items up to the requested limit
     */
    public List<SearchResult> mergeAndRank(
            List<CandidateChunk> vectorCandidates,
            List<CandidateChunk> keywordCandidates,
            int limit
    ) {
        if (limit <= 0) {
            return Collections.emptyList();
        }

        Map<Long, RrfAccumulator> accumulators = new LinkedHashMap<>();

        // 1. Process vector candidates (1-based ranks)
        if (vectorCandidates != null) {
            for (int i = 0; i < vectorCandidates.size(); i++) {
                CandidateChunk chunk = vectorCandidates.get(i);
                int rank = i + 1;
                accumulators.computeIfAbsent(chunk.chunkId(), id -> new RrfAccumulator(chunk))
                        .setVectorRank(rank);
            }
        }

        // 2. Process keyword candidates (1-based ranks)
        if (keywordCandidates != null) {
            for (int i = 0; i < keywordCandidates.size(); i++) {
                CandidateChunk chunk = keywordCandidates.get(i);
                int rank = i + 1;
                accumulators.computeIfAbsent(chunk.chunkId(), id -> new RrfAccumulator(chunk))
                        .setKeywordRank(rank);
            }
        }

        if (accumulators.isEmpty()) {
            return Collections.emptyList();
        }

        // 3. Compute score and sort: descending by score, tie-breaker ascending by chunkId
        return accumulators.values().stream()
                .map(RrfAccumulator::toSearchResult)
                .sorted((a, b) -> {
                    int scoreCmp = Double.compare(b.getRrfScore(), a.getRrfScore());
                    if (scoreCmp != 0) {
                        return scoreCmp;
                    }
                    return Long.compare(a.getChunkId(), b.getChunkId());
                })
                .limit(limit)
                .toList();
    }

    private static class RrfAccumulator {
        private final CandidateChunk metadata;
        private Integer vectorRank;
        private Integer keywordRank;

        RrfAccumulator(CandidateChunk metadata) {
            this.metadata = metadata;
        }

        void setVectorRank(int rank) {
            this.vectorRank = rank;
        }

        void setKeywordRank(int rank) {
            this.keywordRank = rank;
        }

        double computeScore() {
            double score = 0.0;
            if (vectorRank != null) {
                score += 1.0 / (RRF_K + vectorRank);
            }
            if (keywordRank != null) {
                score += 1.0 / (RRF_K + keywordRank);
            }
            return score;
        }

        SearchResult toSearchResult() {
            return SearchResult.builder()
                    .chunkId(metadata.chunkId())
                    .documentId(metadata.documentId())
                    .filename(metadata.filename())
                    .pageNumber(metadata.pageNumber())
                    .chunkIndex(metadata.chunkIndex())
                    .content(metadata.content())
                    .vectorRank(vectorRank)
                    .keywordRank(keywordRank)
                    .rrfScore(computeScore())
                    .build();
        }
    }
}
