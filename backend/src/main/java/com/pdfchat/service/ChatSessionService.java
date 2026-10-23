package com.pdfchat.service;

import com.pdfchat.dto.ChatSessionResponse;
import com.pdfchat.dto.MessageHistoryResponse;
import com.pdfchat.dto.PagedResponse;
import com.pdfchat.entity.ChatSession;
import com.pdfchat.entity.Message;
import com.pdfchat.entity.MessageSource;
import com.pdfchat.entity.User;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.ChatSessionRepository;
import com.pdfchat.repository.MessageRepository;
import com.pdfchat.repository.MessageSourceRepository;
import com.pdfchat.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ChatSessionService {

    private final ChatSessionRepository sessionRepository;
    private final MessageRepository messageRepository;
    private final MessageSourceRepository messageSourceRepository;
    private final UserRepository userRepository;

    @Transactional
    public ChatSessionResponse createSession(Long userId, String requestedTitle) {
        User user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with id: " + userId));

        String title = normalizeTitle(requestedTitle);
        if (title == null) {
            title = "New chat";
        }

        ChatSession session = ChatSession.builder()
                .user(user)
                .title(title)
                .build();

        session = sessionRepository.save(session);
        return toSessionResponse(session);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ChatSessionResponse> listSessions(
            Long userId, int page, int size) {

        Pageable pageable = PageRequest.of(
                page, size, Sort.by(Sort.Direction.DESC, "updatedAt"));

        Page<ChatSession> sessions =
                sessionRepository.findByUser_IdOrderByUpdatedAtDesc(
                        userId, pageable);

        return PagedResponse.from(sessions.map(this::toSessionResponse));
    }

    @Transactional(readOnly = true)
    public ChatSessionResponse getSession(Long sessionId, Long userId) {
        return toSessionResponse(requireOwnedSession(sessionId, userId));
    }

    @Transactional
    public ChatSessionResponse renameSession(
            Long sessionId, Long userId, String requestedTitle) {

        ChatSession session = requireOwnedSession(sessionId, userId);
        String title = normalizeTitle(requestedTitle);

        if (title == null) {
            throw new IllegalArgumentException("Session title cannot be blank");
        }

        session.setTitle(title);
        session.setUpdatedAt(LocalDateTime.now());

        return toSessionResponse(sessionRepository.save(session));
    }

    @Transactional
    public void deleteSession(Long sessionId, Long userId) {
        ChatSession session = requireOwnedSession(sessionId, userId);

        // Existing V4-V6 migrations define ON DELETE CASCADE.
        // PostgreSQL removes dependent messages and message_sources.
        sessionRepository.delete(session);
    }

    @Transactional(readOnly = true)
    public PagedResponse<MessageHistoryResponse> getMessages(
            Long sessionId, Long userId, int page, int size) {

        ChatSession session = requireOwnedSession(sessionId, userId);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.asc("createdAt"),
                        Sort.Order.asc("id")
                )
        );

        Page<Message> messages =
                messageRepository.findBySession_IdOrderByCreatedAtAscIdAsc(
                        session.getId(), pageable);

        List<Long> messageIds = messages.getContent().stream()
                .map(Message::getId)
                .toList();

        Map<Long, List<MessageHistoryResponse.SourceReference>> sourcesByMessage =
                new HashMap<>();

        if (!messageIds.isEmpty()) {
            List<MessageSource> sources =
                    messageSourceRepository.findByMessage_IdIn(messageIds);

            for (MessageSource source : sources) {
                var chunk = source.getChunk();
                var document = chunk.getDocument();

                var reference = new MessageHistoryResponse.SourceReference(
                        chunk.getId(),
                        document.getId(),
                        document.getOriginalFilename(),
                        chunk.getPageNumber(),
                        chunk.getChunkIndex(),
                        source.getSimilarityScore()
                );

                sourcesByMessage.computeIfAbsent(
                        source.getMessage().getId(),
                        ignored -> new ArrayList<>()
                ).add(reference);
            }
        }

        Page<MessageHistoryResponse> responsePage = messages.map(message ->
                new MessageHistoryResponse(
                        message.getId(),
                        message.getRole(),
                        message.getContent(),
                        message.getCreatedAt(),
                        sourcesByMessage.getOrDefault(
                                message.getId(), Collections.emptyList())
                )
        );

        return PagedResponse.from(responsePage);
    }

    /**
     * All lookups deliberately return the same 404 for a nonexistent
     * session and a session belonging to another user.
     */
    @Transactional(readOnly = true)
    public ChatSession requireOwnedSession(Long sessionId, Long userId) {
        if (sessionId == null || sessionId <= 0) {
            throw new ResourceNotFoundException("Chat session not found");
        }

        return sessionRepository.findByIdAndUser_Id(sessionId, userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Chat session not found"));
    }

    @Transactional(readOnly = true)
    public boolean ownsSession(Long sessionId, Long userId) {
        return sessionId != null
                && sessionRepository.findByIdAndUser_Id(sessionId, userId).isPresent();
    }

    private ChatSessionResponse toSessionResponse(ChatSession session) {
        return new ChatSessionResponse(
                session.getId(),
                session.getTitle(),
                session.getCreatedAt(),
                session.getUpdatedAt(),
                messageRepository.countBySession_Id(session.getId())
        );
    }

    private String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            return null;
        }

        String normalized = title.trim();
        return normalized.length() > 255
                ? normalized.substring(0, 255)
                : normalized;
    }
}
