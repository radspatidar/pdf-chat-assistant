package com.pdfchat.controller;

import com.pdfchat.dto.*;
import com.pdfchat.security.SecurityUtils;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.ChatSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/chat/sessions")
@RequiredArgsConstructor
public class ChatSessionController {

    private final ChatSessionService chatSessionService;

    @PostMapping
    public ResponseEntity<ChatSessionResponse> createSession(
            @Valid @RequestBody(required = false)
            CreateChatSessionRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        Long userId = resolveUserId(principal);
        String title = request == null ? null : request.getTitle();

        ChatSessionResponse created =
                chatSessionService.createSession(userId, title);

        return ResponseEntity
                .created(URI.create("/api/chat/sessions/" + created.id()))
                .body(created);
    }

    @GetMapping
    public ResponseEntity<PagedResponse<ChatSessionResponse>> listSessions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal principal) {

        validatePagination(page, size);

        return ResponseEntity.ok(
                chatSessionService.listSessions(
                        resolveUserId(principal), page, size)
        );
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<ChatSessionResponse> getSession(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal) {

        return ResponseEntity.ok(
                chatSessionService.getSession(
                        sessionId, resolveUserId(principal))
        );
    }

    @GetMapping("/{sessionId}/messages")
    public ResponseEntity<PagedResponse<MessageHistoryResponse>> getMessages(
            @PathVariable Long sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal UserPrincipal principal) {

        validatePagination(page, size);

        return ResponseEntity.ok(
                chatSessionService.getMessages(
                        sessionId, resolveUserId(principal), page, size)
        );
    }

    @PatchMapping("/{sessionId}")
    public ResponseEntity<ChatSessionResponse> renameSession(
            @PathVariable Long sessionId,
            @Valid @RequestBody RenameChatSessionRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        return ResponseEntity.ok(
                chatSessionService.renameSession(
                        sessionId,
                        resolveUserId(principal),
                        request.getTitle())
        );
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> deleteSession(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal) {

        chatSessionService.deleteSession(
                sessionId, resolveUserId(principal));

        return ResponseEntity.noContent().build();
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

    private void validatePagination(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException(
                    "Page must be zero or greater");
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100");
        }
    }
}
