package com.pdfchat.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.dto.ChatRequest;
import com.pdfchat.dto.ChatResponse;
import com.pdfchat.dto.Citation;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.AnswerGenerationService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ChatControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AnswerGenerationService answerGenerationService;

    @InjectMocks
    private ChatController chatController;

    private ObjectMapper objectMapper;
    private UserPrincipal testPrincipal;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(chatController)
                .setControllerAdvice(new GlobalExceptionHandler())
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
    @DisplayName("POST /api/chat should return HTTP 200 with grounded answer and citations")
    void shouldReturn200ForValidChat() throws Exception {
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

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query", is("Explain inversion of control")))
                .andExpect(jsonPath("$.answer", containsString("Inversion of control delegates")))
                .andExpect(jsonPath("$.grounded", is(true)))
                .andExpect(jsonPath("$.retrievedChunksCount", is(1)))
                .andExpect(jsonPath("$.citations", hasSize(1)))
                .andExpect(jsonPath("$.citations[0].chunkId", is(101)))
                .andExpect(jsonPath("$.citations[0].pageNumber", is(3)));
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
