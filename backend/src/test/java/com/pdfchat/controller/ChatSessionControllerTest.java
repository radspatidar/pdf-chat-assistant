package com.pdfchat.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.dto.*;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.security.UserPrincipal;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ChatSessionControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ChatSessionService chatSessionService;

    @InjectMocks
    private ChatSessionController chatSessionController;

    private ObjectMapper objectMapper;
    private UserPrincipal testPrincipal;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(chatSessionController)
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
    @DisplayName("POST /api/chat/sessions should create session and return HTTP 201 Created")
    void shouldCreateSession() throws Exception {
        CreateChatSessionRequest request = new CreateChatSessionRequest("Custom Title");
        ChatSessionResponse response = new ChatSessionResponse(
                5L, "Custom Title", LocalDateTime.now(), LocalDateTime.now(), 0L);

        when(chatSessionService.createSession(1L, "Custom Title")).thenReturn(response);

        mockMvc.perform(post("/api/chat/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/chat/sessions/5"))
                .andExpect(jsonPath("$.id", is(5)))
                .andExpect(jsonPath("$.title", is("Custom Title")))
                .andExpect(jsonPath("$.messageCount", is(0)));
    }

    @Test
    @DisplayName("GET /api/chat/sessions should return paginated sessions for authenticated user")
    void shouldListSessions() throws Exception {
        ChatSessionResponse session1 = new ChatSessionResponse(
                1L, "Chat 1", LocalDateTime.now(), LocalDateTime.now(), 2L);
        PagedResponse<ChatSessionResponse> pagedResponse = new PagedResponse<>(
                List.of(session1), 0, 20, 1, 1, true, true);

        when(chatSessionService.listSessions(1L, 0, 20)).thenReturn(pagedResponse);

        mockMvc.perform(get("/api/chat/sessions?page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(1)))
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.totalPages", is(1)));
    }

    @Test
    @DisplayName("GET /api/chat/sessions/{sessionId} should return session details")
    void shouldGetSession() throws Exception {
        ChatSessionResponse session = new ChatSessionResponse(
                10L, "Architecture review", LocalDateTime.now(), LocalDateTime.now(), 4L);

        when(chatSessionService.getSession(10L, 1L)).thenReturn(session);

        mockMvc.perform(get("/api/chat/sessions/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(10)))
                .andExpect(jsonPath("$.title", is("Architecture review")))
                .andExpect(jsonPath("$.messageCount", is(4)));
    }

    @Test
    @DisplayName("GET /api/chat/sessions/{sessionId} for another user's session should return 404")
    void shouldReturn404ForUnownedSession() throws Exception {
        when(chatSessionService.getSession(99L, 1L))
                .thenThrow(new ResourceNotFoundException("Chat session not found"));

        mockMvc.perform(get("/api/chat/sessions/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Chat session not found")));
    }

    @Test
    @DisplayName("GET /api/chat/sessions/{sessionId}/messages should return paginated message history with sources")
    void shouldGetMessages() throws Exception {
        MessageHistoryResponse.SourceReference source = new MessageHistoryResponse.SourceReference(
                101L, 10L, "spring_guide.pdf", 4, 1, 0.032);
        MessageHistoryResponse userMsg = new MessageHistoryResponse(
                1L, "USER", "What is DI?", LocalDateTime.now(), Collections.emptyList());
        MessageHistoryResponse assistantMsg = new MessageHistoryResponse(
                2L, "ASSISTANT", "DI is Dependency Injection", LocalDateTime.now(), List.of(source));

        PagedResponse<MessageHistoryResponse> pagedResponse = new PagedResponse<>(
                List.of(userMsg, assistantMsg), 0, 50, 2, 1, true, true);

        when(chatSessionService.getMessages(5L, 1L, 0, 50)).thenReturn(pagedResponse);

        mockMvc.perform(get("/api/chat/sessions/5/messages?page=0&size=50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].role", is("USER")))
                .andExpect(jsonPath("$.content[1].role", is("ASSISTANT")))
                .andExpect(jsonPath("$.content[1].sources", hasSize(1)))
                .andExpect(jsonPath("$.content[1].sources[0].filename", is("spring_guide.pdf")));
    }

    @Test
    @DisplayName("PATCH /api/chat/sessions/{sessionId} should rename session")
    void shouldRenameSession() throws Exception {
        RenameChatSessionRequest request = new RenameChatSessionRequest("Renamed Title");
        ChatSessionResponse response = new ChatSessionResponse(
                5L, "Renamed Title", LocalDateTime.now(), LocalDateTime.now(), 2L);

        when(chatSessionService.renameSession(5L, 1L, "Renamed Title")).thenReturn(response);

        mockMvc.perform(patch("/api/chat/sessions/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(5)))
                .andExpect(jsonPath("$.title", is("Renamed Title")));
    }

    @Test
    @DisplayName("PATCH /api/chat/sessions/{sessionId} with blank title should return 400 Bad Request")
    void shouldReturn400OnBlankTitleRename() throws Exception {
        RenameChatSessionRequest request = new RenameChatSessionRequest("   ");

        mockMvc.perform(patch("/api/chat/sessions/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("DELETE /api/chat/sessions/{sessionId} should delete session and return 204 No Content")
    void shouldDeleteSession() throws Exception {
        doNothing().when(chatSessionService).deleteSession(5L, 1L);

        mockMvc.perform(delete("/api/chat/sessions/5"))
                .andExpect(status().isNoContent());

        verify(chatSessionService).deleteSession(5L, 1L);
    }

    @Test
    @DisplayName("GET /api/chat/sessions without authentication should return 401 Unauthorized")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        SecurityContextHolder.clearContext();

        mockMvc.perform(get("/api/chat/sessions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }
}
