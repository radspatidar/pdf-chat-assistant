package com.pdfchat.service;

import com.pdfchat.dto.SearchRequest;
import com.pdfchat.dto.SearchResponse;
import com.pdfchat.dto.SearchResult;
import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.HybridSearchRepository;
import com.pdfchat.repository.HybridSearchRepository.CandidateChunk;
import com.pdfchat.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HybridSearchServiceTest {

    @Mock
    private EmbeddingService embeddingService;

    @Mock
    private HybridSearchRepository hybridSearchRepository;

    @Mock
    private RrfRankingService rrfRankingService;

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private HybridSearchService hybridSearchService;

    private User testUser;
    private Document testDoc;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("user@pdfchat.com");

        testDoc = Document.builder()
                .id(10L)
                .user(testUser)
                .originalFilename("sample.pdf")
                .status("COMPLETED")
                .build();
    }

    @Test
    @DisplayName("Should execute hybrid search successfully and return ranked response")
    void shouldExecuteHybridSearchSuccessfully() {
        SearchRequest req = SearchRequest.builder()
                .query("Spring Boot dependency injection")
                .documentIds(List.of(10L))
                .limit(5)
                .build();

        float[] mockVector = new float[384];
        mockVector[0] = 0.5f;

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.findById(10L)).thenReturn(Optional.of(testDoc));
        when(embeddingService.getEmbeddings(List.of("Spring Boot dependency injection"), "query"))
                .thenReturn(List.of(mockVector));

        CandidateChunk vecChunk = new CandidateChunk(101L, 10L, "sample.pdf", 1, 0, "Spring text", 0.08);
        CandidateChunk kwChunk = new CandidateChunk(101L, 10L, "sample.pdf", 1, 0, "Spring text", 0.9);

        when(hybridSearchRepository.findVectorCandidates(eq(mockVector), eq(1L), eq(List.of(10L)), eq(20)))
                .thenReturn(List.of(vecChunk));
        when(hybridSearchRepository.findKeywordCandidates(eq("Spring Boot dependency injection"), eq(1L), eq(List.of(10L)), eq(20)))
                .thenReturn(List.of(kwChunk));

        SearchResult mockResult = SearchResult.builder()
                .chunkId(101L)
                .documentId(10L)
                .filename("sample.pdf")
                .pageNumber(1)
                .chunkIndex(0)
                .content("Spring text")
                .vectorRank(1)
                .keywordRank(1)
                .rrfScore(0.0327)
                .build();

        when(rrfRankingService.mergeAndRank(anyList(), anyList(), eq(5)))
                .thenReturn(List.of(mockResult));

        SearchResponse response = hybridSearchService.search(req, 1L);

        assertThat(response).isNotNull();
        assertThat(response.getQuery()).isEqualTo("Spring Boot dependency injection");
        assertThat(response.getTotalResults()).isEqualTo(1);
        assertThat(response.getResults().get(0).getChunkId()).isEqualTo(101L);
        assertThat(response.getResults().get(0).getPageNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("Unknown user ID should throw IllegalArgumentException")
    void unknownUserShouldThrowException() {
        SearchRequest req = SearchRequest.builder().query("test").build();
        when(userRepository.existsById(999L)).thenReturn(false);

        assertThatThrownBy(() -> hybridSearchService.search(req, 999L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found with id: 999");
    }

    @Test
    @DisplayName("Searching document belonging to another user should throw ResourceNotFoundException to eliminate oracle")
    void accessControlViolationShouldThrowNotFoundToPreventOracle() {
        User otherUser = new User();
        otherUser.setId(2L);
        Document otherDoc = Document.builder().id(20L).user(otherUser).status("COMPLETED").build();

        SearchRequest req = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(20L))
                .build();

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.findById(20L)).thenReturn(Optional.of(otherDoc));

        assertThatThrownBy(() -> hybridSearchService.search(req, 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Document not found with id: 20");
    }

    @Test
    @DisplayName("Searching with omitted documentIds when user has no completed documents should return empty without querying")
    void omittedDocIdsWithNoCompletedDocsShouldReturnEmpty() {
        SearchRequest req = SearchRequest.builder().query("test").build();

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.existsByUserIdAndStatus(1L, "COMPLETED")).thenReturn(false);

        SearchResponse response = hybridSearchService.search(req, 1L);

        assertThat(response).isNotNull();
        assertThat(response.getResults()).isEmpty();
        verifyNoInteractions(embeddingService);
        verifyNoInteractions(hybridSearchRepository);
    }

    @Test
    @DisplayName("Searching document that is not completed should throw IllegalArgumentException")
    void incompleteDocumentShouldThrowIllegalArgumentException() {
        Document pendingDoc = Document.builder().id(30L).user(testUser).status("PROCESSING").build();

        SearchRequest req = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(30L))
                .build();

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.findById(30L)).thenReturn(Optional.of(pendingDoc));

        assertThatThrownBy(() -> hybridSearchService.search(req, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not completed");
    }

    @Test
    @DisplayName("Non-existent document ID should throw ResourceNotFoundException")
    void nonExistentDocumentShouldThrowNotFound() {
        SearchRequest req = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(999L))
                .build();

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> hybridSearchService.search(req, 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Document not found with id: 999");
    }

    @Test
    @DisplayName("Embedding service failure should throw RuntimeException without silent empty return")
    void embeddingServiceFailureShouldThrowException() {
        SearchRequest req = SearchRequest.builder().query("fail test").build();

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.existsByUserIdAndStatus(1L, "COMPLETED")).thenReturn(true);
        when(embeddingService.getEmbeddings(anyList(), anyString()))
                .thenThrow(new RuntimeException("Connection refused: embedding-service:8001"));

        assertThatThrownBy(() -> hybridSearchService.search(req, 1L))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Embedding service failure");
    }

    @Test
    @DisplayName("Empty candidates from both branches should return empty SearchResponse")
    void emptyCandidatesShouldReturnEmptyResponse() {
        SearchRequest req = SearchRequest.builder().query("unmatched query").build();
        float[] mockVector = new float[384];

        when(userRepository.existsById(1L)).thenReturn(true);
        when(documentRepository.existsByUserIdAndStatus(1L, "COMPLETED")).thenReturn(true);
        when(embeddingService.getEmbeddings(anyList(), anyString())).thenReturn(List.of(mockVector));
        when(hybridSearchRepository.findVectorCandidates(any(), anyLong(), any(), anyInt()))
                .thenReturn(Collections.emptyList());
        when(hybridSearchRepository.findKeywordCandidates(anyString(), anyLong(), any(), anyInt()))
                .thenReturn(Collections.emptyList());

        SearchResponse response = hybridSearchService.search(req, 1L);

        assertThat(response).isNotNull();
        assertThat(response.getTotalResults()).isEqualTo(0);
        assertThat(response.getResults()).isEmpty();
        verifyNoInteractions(rrfRankingService);
    }
}
