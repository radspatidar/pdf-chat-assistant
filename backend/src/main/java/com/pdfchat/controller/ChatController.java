package com.pdfchat.controller;

import com.pdfchat.dto.ChatRequest;
import com.pdfchat.dto.ChatResponse;
import com.pdfchat.security.SecurityUtils;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.AnswerGenerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller exposing document-grounded question answering via Phase 8 LLM generation.
 * All authorization is derived strictly from the authenticated security principal.
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final AnswerGenerationService answerGenerationService;

    /**
     * Answers a user question strictly grounded in the content of the user's uploaded documents.
     * User identity is strictly derived from the verified security context.
     * Client-controlled identity parameters are not trusted for authorization.
     *
     * @param request   Question query, optional document IDs and topK
     * @param principal Authenticated user principal
     * @return ChatResponse with grounded answer text, supporting citations, and grounding status
     */
    @PostMapping
    public ResponseEntity<ChatResponse> chat(
            @Valid @RequestBody ChatRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long authenticatedUserId = resolveUserId(principal);

        log.info("Received chat request: query='{}', docIds={}, topK={}, authenticatedUserId={}",
                request.getQuery(), request.getDocumentIds(), request.getTopK(), authenticatedUserId);

        ChatResponse response = answerGenerationService.generateAnswer(request, authenticatedUserId);
        return ResponseEntity.ok(response);
    }

    private Long resolveUserId(UserPrincipal principal) {
        if (principal != null && principal.getId() != null) {
            return principal.getId();
        }
        if (SecurityUtils.isAuthenticated()) {
            return SecurityUtils.getAuthenticatedUserId();
        }
        throw new SecurityException("Full authentication is required to access this resource");
    }
}
