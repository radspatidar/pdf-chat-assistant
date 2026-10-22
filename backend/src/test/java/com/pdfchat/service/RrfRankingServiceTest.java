package com.pdfchat.service;

import com.pdfchat.dto.SearchResult;
import com.pdfchat.repository.HybridSearchRepository.CandidateChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class RrfRankingServiceTest {

    private RrfRankingService rrfRankingService;

    @BeforeEach
    void setUp() {
        rrfRankingService = new RrfRankingService();
    }

    private CandidateChunk createChunk(Long id, Long docId, String content, double score) {
        return new CandidateChunk(id, docId, "doc" + docId + ".pdf", 1, 0, content, score);
    }

    @Test
    @DisplayName("RRF merges both branches and accumulates scores for duplicates")
    void mergeBothBranchesWithDuplicateAccumulation() {
        // Vector candidate list: ranks 1, 2, 3
        List<CandidateChunk> vectorCandidates = List.of(
                createChunk(101L, 1L, "Vector rank 1 chunk", 0.05),
                createChunk(102L, 1L, "Vector rank 2 chunk", 0.12),
                createChunk(103L, 1L, "Vector rank 3 chunk", 0.18)
        );

        // Keyword candidate list: ranks 1, 2, 3
        // Notice chunk 102 is rank 1 in keyword!
        List<CandidateChunk> keywordCandidates = List.of(
                createChunk(102L, 1L, "Vector rank 2 chunk", 0.95),
                createChunk(104L, 2L, "Keyword only chunk", 0.80),
                createChunk(101L, 1L, "Vector rank 1 chunk", 0.65)
        );

        List<SearchResult> results = rrfRankingService.mergeAndRank(vectorCandidates, keywordCandidates, 10);

        // Total unique chunks: 101, 102, 103, 104 -> 4 items
        assertThat(results).hasSize(4);

        // Score calculations:
        // Chunk 101: vRank=1, kRank=3 -> 1/(60+1) + 1/(60+3) = 1/61 + 1/63 ≈ 0.016393 + 0.015873 = 0.032266
        // Chunk 102: vRank=2, kRank=1 -> 1/(60+2) + 1/(60+1) = 1/62 + 1/61 ≈ 0.016129 + 0.016393 = 0.032522
        // Chunk 103: vRank=3, kRank=null -> 1/(60+3) = 1/63 ≈ 0.015873
        // Chunk 104: vRank=null, kRank=2 -> 1/(60+2) = 1/62 ≈ 0.016129

        // Rank 1 must be chunk 102 (highest RRF score)
        SearchResult top1 = results.get(0);
        assertThat(top1.getChunkId()).isEqualTo(102L);
        assertThat(top1.getVectorRank()).isEqualTo(2);
        assertThat(top1.getKeywordRank()).isEqualTo(1);
        assertThat(top1.getRrfScore()).isCloseTo(1.0 / 62.0 + 1.0 / 61.0, offset(0.0001));

        // Rank 2 must be chunk 101
        SearchResult top2 = results.get(1);
        assertThat(top2.getChunkId()).isEqualTo(101L);
        assertThat(top2.getVectorRank()).isEqualTo(1);
        assertThat(top2.getKeywordRank()).isEqualTo(3);
        assertThat(top2.getRrfScore()).isCloseTo(1.0 / 61.0 + 1.0 / 63.0, offset(0.0001));

        // Rank 3 must be chunk 104 (keyword rank 2 -> 1/62 ≈ 0.0161)
        SearchResult top3 = results.get(2);
        assertThat(top3.getChunkId()).isEqualTo(104L);
        assertThat(top3.getVectorRank()).isNull();
        assertThat(top3.getKeywordRank()).isEqualTo(2);

        // Rank 4 must be chunk 103 (vector rank 3 -> 1/63 ≈ 0.0158)
        SearchResult top4 = results.get(3);
        assertThat(top4.getChunkId()).isEqualTo(103L);
        assertThat(top4.getVectorRank()).isEqualTo(3);
        assertThat(top4.getKeywordRank()).isNull();
    }

    @Test
    @DisplayName("Deterministic tie-breaking when RRF scores are identical")
    void deterministicTieBreakingOnChunkId() {
        // Both chunks appear only in vector at rank 1 and keyword at rank 1?
        // Let's create two chunks with identical ranks in their respective single lists:
        // Chunk 200: vector rank 1 -> 1/61
        // Chunk 100: keyword rank 1 -> 1/61
        List<CandidateChunk> vectorCandidates = List.of(
                createChunk(200L, 1L, "Content 200", 0.1)
        );
        List<CandidateChunk> keywordCandidates = List.of(
                createChunk(100L, 1L, "Content 100", 0.9)
        );

        List<SearchResult> results = rrfRankingService.mergeAndRank(vectorCandidates, keywordCandidates, 5);
        assertThat(results).hasSize(2);

        // Both have score 1/61 ≈ 0.016393
        assertThat(results.get(0).getRrfScore()).isEqualTo(results.get(1).getRrfScore());
        // Deterministic tie breaker: chunkId ASC (100 before 200)
        assertThat(results.get(0).getChunkId()).isEqualTo(100L);
        assertThat(results.get(1).getChunkId()).isEqualTo(200L);
    }

    @Test
    @DisplayName("RRF respects requested limit parameter")
    void respectsLimitParameter() {
        List<CandidateChunk> vectorCandidates = List.of(
                createChunk(1L, 1L, "c1", 0.1),
                createChunk(2L, 1L, "c2", 0.2),
                createChunk(3L, 1L, "c3", 0.3),
                createChunk(4L, 1L, "c4", 0.4)
        );

        List<SearchResult> results = rrfRankingService.mergeAndRank(vectorCandidates, Collections.emptyList(), 2);
        assertThat(results).hasSize(2);
        assertThat(results.get(0).getChunkId()).isEqualTo(1L);
        assertThat(results.get(1).getChunkId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("RRF returns empty list when both branches are empty or limit <= 0")
    void handlesEmptyInputsAndZeroLimit() {
        assertThat(rrfRankingService.mergeAndRank(Collections.emptyList(), Collections.emptyList(), 5)).isEmpty();
        assertThat(rrfRankingService.mergeAndRank(null, null, 5)).isEmpty();

        List<CandidateChunk> list = List.of(createChunk(1L, 1L, "c1", 0.1));
        assertThat(rrfRankingService.mergeAndRank(list, list, 0)).isEmpty();
        assertThat(rrfRankingService.mergeAndRank(list, list, -1)).isEmpty();
    }
}
