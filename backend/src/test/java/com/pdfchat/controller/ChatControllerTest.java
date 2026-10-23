package com.pdfchat.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.dto.ChatRequest;
import com.pdfchat.dto.ChatResponse;
import com.pdfchat.dto.ChatSessionResponse;
import com.pdfchat.dto.Citation;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.AnswerGenerationService;
import com.pdfchat.service.ChatPersistenceService;
import com.pdfchat.service.ChatSessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ChatControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AnswerGenerationService answerGenerationService;

    @Mock
    private ChatSessionService chatSessionService;

    @Mock
    private ChatPersistenceService chatPersistenceService;

    @InjectMocks
    private ChatController chatController;

    private ObjectMapper objectMapper;
    private UserPrincipal testPrincipal;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(chatController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        objectMapper = new ObjectMapper();

        testPrincipal = UserPrincipal.create(1L, "user@pdfchat.com", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(testPrincipal, null, testPrincipal.getAuthorities())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/chat should create new session when sessionId is omitted and return persisted exchange")
    void shouldReturn200ForValidChatWithoutSession() throws Exception {
        ChatRequest request = ChatRequest.builder()
                .query("Explain inversion of control")
                .topK(3)
                .build();

        Citation citation = Citation.builder()
                .chunkId(101L)
                .documentId(1L)
                .filename("spring_guide.pdf")
                .pageNumber(3)
                .chunkIndex(2)
                .snippet("Inversion of control delegates...")
                .rrfScore(0.0325)
                .build();

        ChatResponse response = ChatResponse.builder()
                .query(request.getQuery())
                .answer("Inversion of control delegates dependency creation to the framework.")
                .citations(List.of(citation))
                .grounded(true)
                .retrievedChunksCount(1)
                .build();

        when(answerGenerationService.generateAnswer(any(ChatRequest.class), eq(1L))).thenReturn(response);
        when(chatSessionService.createSession(eq(1L), anyString()))
                .thenReturn(new ChatSessionResponse(10L, "Explain inversion of control", LocalDateTime.now(), LocalDateTime.now(), 0L));

        ChatResponse persistedResponse = ChatResponse.builder()
                .query(response.getQuery())
                .answer(response.getAnswer())
                .citations(response.getCitations())
                .grounded(true)
                .retrievedChunksCount(1)
                .sessionId(10L)
                .userMessageId(101L)
                .assistantMessageId(102L)
                .build();

        when(chatPersistenceService.persistExchange(eq(10L), eq(1L), eq(request.getQuery()), eq(response)))
                .thenReturn(persistedResponse);

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query", is("Explain inversion of control")))
                .andExpect(jsonPath("$.answer", containsString("Inversion of control delegates")))
                .andExpect(jsonPath("$.grounded", is(true)))
                .andExpect(jsonPath("$.sessionId", is(10)))
                .andExpect(jsonPath("$.userMessageId", is(101)))
                .andExpect(jsonPath("$.assistantMessageId", is(102)))
                .andExpect(jsonPath("$.citations", hasSize(1)))
                .andExpect(jsonPath("$.citations[0].chunkId", is(101)));

        verify(chatSessionService).createSession(eq(1L), eq("Explain inversion of control"));
    }

    @Test
    @DisplayName("POST /api/chat with existing valid sessionId should verify ownership and append messages")
    void shouldAppendToExistingSessionWhenSessionIdSupplied() throws Exception {
        ChatRequest request = ChatRequest.builder()
                .query("Can you give an example?")
                .sessionId(55L)
                .build();

        ChatResponse response = ChatResponse.builder()
                .query(request.getQuery())
                .answer("For example, @Autowired injects a bean into a constructor.")
                .citations(Collections.emptyList())
                .grounded(true)
                .retrievedChunksCount(1)
                .build();

        when(answerGenerationService.generateAnswer(any(ChatRequest.class), eq(1L))).thenReturn(response);

        ChatResponse persistedResponse = ChatResponse.builder()
                .query(response.getQuery())
                .answer(response.getAnswer())
                .citations(Collections.emptyList())
                .grounded(true)
                .retrievedChunksCount(1)
                .sessionId(55L)
                .userMessageId(201L)
                .assistantMessageId(202L)
                .build();

        when(chatPersistenceService.persistExchange(eq(55L), eq(1L), eq(request.getQuery()), eq(response)))
                .thenReturn(persistedResponse);

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId", is(55)))
                .andExpect(jsonPath("$.userMessageId", is(201)))
                .andExpect(jsonPath("$.assistantMessageId", is(202)));

        verify(chatSessionService).requireOwnedSession(55L, 1L);
        verify(chatSessionService, never()).createSession(anyLong(), anyString());
    }

    @Test
    @DisplayName("POST /api/chat with someone else's sessionId should fail with 404 before calling LLM")
    void shouldReturn404WhenSessionBelongsToAnotherUser() throws Exception {
        ChatRequest request = ChatRequest.builder()
                .query("Intruder query")
                .sessionId(999L)
                .build();

        doThrow(new ResourceNotFoundException("Chat session not found"))
                .when(chatSessionService).requireOwnedSession(999L, 1L);

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Chat session not found")));

        verifyNoInteractions(answerGenerationService);
        verifyNoInteractions(chatPersistenceService);
    }

    @Test
    @DisplayName("POST /api/chat should return HTTP 200 with abstention when documents lack information")
    void shouldReturn200WithAbstention() throws Exception {
        ChatRequest request = ChatRequest.builder()
                .query("What is the recipe for chocolate cake?")
                .build();

        ChatResponse response = ChatResponse.builder()
                .query(request.getQuery())
                .answer(AnswerGenerationService.ABSTENTION_MESSAGE)
                .citations(Collections.emptyList())
                .grounded(false)
                .retrievedChunksCount(0)
                .build();

        when(answerGenerationService.generateAnswer(any(ChatRequest.class), eq(1L))).thenReturn(response);
        when(chatSessionService.createSession(eq(1L), anyString()))
                .thenReturn(new ChatSessionResponse(12L, "What is the recipe for chocolate cake?", LocalDateTime.now(), LocalDateTime.now(), 0L));

        when(chatPersistenceService.persistExchange(eq(12L), eq(1L), anyString(), any(ChatResponse.class)))
                .thenAnswer(inv -> inv.getArgument(3));

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded", is(false)))
                .andExpect(jsonPath("$.citations", hasSize(0)))
                .andExpect(jsonPath("$.answer", containsString("do not contain enough information")));
    }

    @Test
    @DisplayName("POST /api/chat without authentication should return HTTP 401 Unauthorized")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        SecurityContextHolder.clearContext();

        ChatRequest request = ChatRequest.builder()
                .query("Valid query")
                .build();

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }

    @Test
    @DisplayName("POST /api/chat with blank query should return HTTP 400 Bad Request")
    void shouldReturn400WhenQueryBlank() throws Exception {
        ChatRequest request = ChatRequest.builder()
                .query("   ")
                .build();

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/chat when document not found should return HTTP 404")
    void shouldReturn404WhenDocumentNotFound() throws Exception {
        ChatRequest request = ChatRequest.builder()
                .query("Valid query")
                .documentIds(List.of(999L))
                .build();

        when(answerGenerationService.generateAnswer(any(ChatRequest.class), eq(1L)))
                .thenThrow(new ResourceNotFoundException("Document not found with id: '999'"));

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", containsString("Document not found with id: '999'")));
    }
}
