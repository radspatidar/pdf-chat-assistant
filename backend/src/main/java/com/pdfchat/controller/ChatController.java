package com.pdfchat.controller;

import com.pdfchat.dto.ChatRequest;
import com.pdfchat.dto.ChatResponse;
import com.pdfchat.dto.ChatSessionResponse;
import com.pdfchat.security.SecurityUtils;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.AnswerGenerationService;
import com.pdfchat.service.ChatPersistenceService;
import com.pdfchat.service.ChatSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final AnswerGenerationService answerGenerationService;
    private final ChatSessionService chatSessionService;
    private final ChatPersistenceService chatPersistenceService;

    @PostMapping
    public ResponseEntity<ChatResponse> chat(
            @Valid @RequestBody ChatRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        Long userId = resolveUserId(principal);

        request.validate();

        Long sessionId = request.getSessionId();

        // Verify ownership before expensive retrieval or LLM inference.
        if (sessionId != null) {
            chatSessionService.requireOwnedSession(sessionId, userId);
        }

        log.info(
                "Chat request received: sessionId={}, topK={}, userId={}",
                sessionId, request.getTopK(), userId
        );

        ChatResponse response =
                answerGenerationService.generateAnswer(request, userId);

        // A failed inference must not create an empty new session.
        if (sessionId == null) {
            String title = createTitle(request.getQuery());

            ChatSessionResponse created =
                    chatSessionService.createSession(userId, title);

            sessionId = created.id();
        }

        ChatResponse persisted = chatPersistenceService.persistExchange(
                sessionId,
                userId,
                request.getQuery(),
                response
        );

        return ResponseEntity.ok(persisted);
    }

    private String createTitle(String query) {
        if (query == null || query.isBlank()) {
            return "New chat";
        }

        String title = query.trim();
        if (title.length() > 80) {
            title = title.substring(0, 77) + "...";
        }

        return title;
    }

    private Long resolveUserId(UserPrincipal principal) {
        if (principal != null && principal.getId() != null) {
            return principal.getId();
        }

        if (SecurityUtils.isAuthenticated()) {
            return SecurityUtils.getAuthenticatedUserId();
        }

        throw new SecurityException(
                "Full authentication is required to access this resource");
    }
}
