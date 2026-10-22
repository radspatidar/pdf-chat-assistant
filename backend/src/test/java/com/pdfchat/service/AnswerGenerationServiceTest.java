package com.pdfchat.service;

import com.pdfchat.dto.*;
import com.pdfchat.exception.TooManyRequestsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnswerGenerationServiceTest {

    @Mock
    private HybridSearchService hybridSearchService;

    @Mock
    private ChatModel chatModel;

    private AnswerGenerationService answerGenerationService;

    private Long testUserId;
    private SearchResult resultChunk1;
    private SearchResult resultChunk2;

    @BeforeEach
    void setUp() {
        testUserId = 1L;
        answerGenerationService = new AnswerGenerationService(hybridSearchService, chatModel, 2);

        resultChunk1 = SearchResult.builder()
                .chunkId(101L)
                .documentId(10L)
                .filename("architecture.pdf")
                .pageNumber(4)
                .chunkIndex(1)
                .content("Inversion of Control delegates object creation and dependency injection to the container.")
                .rrfScore(0.032)
                .build();

        resultChunk2 = SearchResult.builder()
                .chunkId(102L)
                .documentId(10L)
                .filename("architecture.pdf")
                .pageNumber(5)
                .chunkIndex(2)
                .content("Beans in Spring are managed lifecycle components.")
                .rrfScore(0.029)
                .build();
    }

    @Test
    @DisplayName("Should generate grounded answer and selectively attach only cited passages")
    void shouldValidateModelCitationsAndOnlyIncludeReferencedPassages() {
        ChatRequest request = ChatRequest.builder()
                .query("What does Inversion of Control do?")
                .topK(3)
                .build();

        SearchResponse searchResponse = SearchResponse.of(request.getQuery(), List.of(resultChunk1, resultChunk2));
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId))).thenReturn(searchResponse);

        // Model only references Passage 1 (Doc 10, Page 4)
        String generatedText = "Inversion of Control delegates object creation to the container [Doc 10, Page 4].";
        AssistantMessage assistantMessage = new AssistantMessage(generatedText);
        Generation generation = new Generation(assistantMessage);
        org.springframework.ai.chat.model.ChatResponse mockAiResponse =
                new org.springframework.ai.chat.model.ChatResponse(List.of(generation));

        when(chatModel.call(any(Prompt.class))).thenReturn(mockAiResponse);

        ChatResponse response = answerGenerationService.generateAnswer(request, testUserId);

        assertThat(response).isNotNull();
        assertThat(response.isGrounded()).isTrue();
        assertThat(response.getAnswer()).isEqualTo(generatedText);
        // Retain only the explicitly cited passage (Chunk 101), eliminating blind attribution of Chunk 102
        assertThat(response.getCitations()).hasSize(1);
        assertThat(response.getCitations().get(0).getChunkId()).isEqualTo(101L);
        assertThat(response.getCitations().get(0).getPageNumber()).isEqualTo(4);
    }

    @Test
    @DisplayName("Should discard hallucinated citation when model cites document not in retrieved context")
    void shouldDropHallucinatedCitationNotPresentInContext() {
        ChatRequest request = ChatRequest.builder()
                .query("What is the system design?")
                .build();

        SearchResponse searchResponse = SearchResponse.of(request.getQuery(), List.of(resultChunk1));
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId))).thenReturn(searchResponse);

        // Model hallucinates a citation to Document 999 which was NEVER retrieved
        String generatedText = "The architecture uses microservices [Doc 999, Page 1].";
        AssistantMessage assistantMessage = new AssistantMessage(generatedText);
        Generation generation = new Generation(assistantMessage);
        org.springframework.ai.chat.model.ChatResponse mockAiResponse =
                new org.springframework.ai.chat.model.ChatResponse(List.of(generation));

        when(chatModel.call(any(Prompt.class))).thenReturn(mockAiResponse);

        ChatResponse response = answerGenerationService.generateAnswer(request, testUserId);

        assertThat(response).isNotNull();
        // Citation to Doc 999 is dropped because Doc 999 is not in validDocIds
        assertThat(response.getCitations()).isEmpty();
    }

    @Test
    @DisplayName("Should keep nuanced answer grounded when explaining facts and noting an exclusion")
    void shouldKeepNuancedAnswerGroundedWhenMentioningExclusions() {
        ChatRequest request = ChatRequest.builder()
                .query("Does the architecture cover cloud failover?")
                .build();

        SearchResponse searchResponse = SearchResponse.of(request.getQuery(), List.of(resultChunk1));
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId))).thenReturn(searchResponse);

        // Comprehensive answer that answers what is known, while noting an exclusion
        String generatedText = "The system implements Inversion of Control for dependency management [Doc 10, Page 4]. However, there is no mention of cloud failover protocols in the architecture documentation.";
        AssistantMessage assistantMessage = new AssistantMessage(generatedText);
        Generation generation = new Generation(assistantMessage);
        org.springframework.ai.chat.model.ChatResponse mockAiResponse =
                new org.springframework.ai.chat.model.ChatResponse(List.of(generation));

        when(chatModel.call(any(Prompt.class))).thenReturn(mockAiResponse);

        ChatResponse response = answerGenerationService.generateAnswer(request, testUserId);

        assertThat(response).isNotNull();
        assertThat(response.isGrounded()).isTrue();
        assertThat(response.getCitations()).hasSize(1);
        assertThat(response.getCitations().get(0).getChunkId()).isEqualTo(101L);
    }

    @Test
    @DisplayName("Should enforce concurrency limit via Semaphore and throw TooManyRequestsException")
    void shouldEnforceConcurrencyLimitViaSemaphore() {
        // Construct service with concurrency limit = 1
        AnswerGenerationService singleThreadService = new AnswerGenerationService(hybridSearchService, chatModel, 1);

        ChatRequest request = ChatRequest.builder().query("Test concurrency").build();
        SearchResponse searchResponse = SearchResponse.of(request.getQuery(), List.of(resultChunk1));
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId))).thenReturn(searchResponse);

        // Simulate long-running inference holding the only permit
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            // While holding permit, second request should fail immediately with capacity limit
            assertThatThrownBy(() -> singleThreadService.generateAnswer(request, testUserId))
                    .isInstanceOf(TooManyRequestsException.class)
                    .hasMessageContaining("maximum capacity");
            return new org.springframework.ai.chat.model.ChatResponse(
                    List.of(new Generation(new AssistantMessage("Response [Doc 10, Page 4]"))));
        });

        ChatResponse response = singleThreadService.generateAnswer(request, testUserId);
        assertThat(response).isNotNull();
    }

    @Test
    @DisplayName("Should clamp prompt context passages to MAX_CONTEXT_CHARS budget")
    void shouldClampPromptContextPassagesToBudget() {
        // Create 20 large chunks that exceed MAX_CONTEXT_CHARS (10,000 chars)
        String largeChunkText = "A".repeat(1200);
        List<SearchResult> manyChunks = new java.util.ArrayList<>();
        for (long i = 1; i <= 15; i++) {
            manyChunks.add(SearchResult.builder()
                    .chunkId(i)
                    .documentId(10L)
                    .filename("large.pdf")
                    .pageNumber((int) i)
                    .chunkIndex((int) i)
                    .content(largeChunkText)
                    .build());
        }

        ChatRequest request = ChatRequest.builder().query("Test budget").topK(15).build();
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId)))
                .thenReturn(SearchResponse.of(request.getQuery(), manyChunks));

        AssistantMessage msg = new AssistantMessage("Answer [Doc 10, Page 1]");
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new org.springframework.ai.chat.model.ChatResponse(List.of(new Generation(msg))));

        answerGenerationService.generateAnswer(request, testUserId);

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        String fullPromptText = promptCaptor.getValue().getContents();

        // Verify that prompt context was clamped and does not exceed budget
        assertThat(fullPromptText.length()).isLessThan(AnswerGenerationService.MAX_CONTEXT_CHARS + 2000);
    }

    @Test
    @DisplayName("Should abstain early without invoking LLM when retrieval yields 0 candidates")
    void shouldAbstainEarlyWhenNoChunksRetrieved() {
        ChatRequest request = ChatRequest.builder()
                .query("Completely unrelated topic")
                .topK(5)
                .build();

        SearchResponse emptySearchResponse = SearchResponse.of(request.getQuery(), Collections.emptyList());
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId))).thenReturn(emptySearchResponse);

        ChatResponse response = answerGenerationService.generateAnswer(request, testUserId);

        assertThat(response).isNotNull();
        assertThat(response.isGrounded()).isFalse();
        assertThat(response.getAnswer()).isEqualTo(AnswerGenerationService.ABSTENTION_MESSAGE);
        assertThat(response.getCitations()).isEmpty();
        assertThat(response.getRetrievedChunksCount()).isEqualTo(0);

        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    @DisplayName("Should mark response ungrounded and clear citations when LLM declares lack of information")
    void shouldDetectLLMAbstentionPhrase() {
        ChatRequest request = ChatRequest.builder()
                .query("Who founded OpenAI?")
                .build();

        SearchResponse searchResponse = SearchResponse.of(request.getQuery(), List.of(resultChunk1));
        when(hybridSearchService.search(any(SearchRequest.class), eq(testUserId))).thenReturn(searchResponse);

        String abstentionResponse = "The provided documents do not contain enough information to answer this question.";
        AssistantMessage assistantMessage = new AssistantMessage(abstentionResponse);
        Generation generation = new Generation(assistantMessage);
        org.springframework.ai.chat.model.ChatResponse mockAiResponse =
                new org.springframework.ai.chat.model.ChatResponse(List.of(generation));

        when(chatModel.call(any(Prompt.class))).thenReturn(mockAiResponse);

        ChatResponse response = answerGenerationService.generateAnswer(request, testUserId);

        assertThat(response).isNotNull();
        assertThat(response.isGrounded()).isFalse();
        assertThat(response.getAnswer()).isEqualTo(abstentionResponse);
        assertThat(response.getCitations()).isEmpty();
    }

    @Test
    @DisplayName("Should validate parameters and reject invalid inputs")
    void shouldRejectInvalidInputs() {
        assertThatThrownBy(() -> answerGenerationService.generateAnswer(null, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Chat request must not be null");

        ChatRequest validReq = ChatRequest.builder().query("Valid query").build();
        assertThatThrownBy(() -> answerGenerationService.generateAnswer(validReq, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid user ID is required");

        assertThatThrownBy(() -> answerGenerationService.generateAnswer(validReq, -1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid user ID is required");
    }
}
