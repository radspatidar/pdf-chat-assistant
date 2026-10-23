package com.pdfchat.service;

import com.pdfchat.dto.ChatResponse;
import com.pdfchat.dto.Citation;
import com.pdfchat.entity.ChatSession;
import com.pdfchat.entity.DocumentChunk;
import com.pdfchat.entity.Message;
import com.pdfchat.entity.MessageSource;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.ChatSessionRepository;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.MessageRepository;
import com.pdfchat.repository.MessageSourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ChatPersistenceService {

    private final ChatSessionRepository sessionRepository;
    private final MessageRepository messageRepository;
    private final MessageSourceRepository messageSourceRepository;
    private final DocumentChunkRepository chunkRepository;

    @Transactional
    public ChatResponse persistExchange(
            Long sessionId,
            Long userId,
            String question,
            ChatResponse response) {

        if (response == null) {
            throw new IllegalArgumentException("Chat response is required");
        }

        ChatSession session = sessionRepository
                .findByIdAndUser_Id(sessionId, userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Chat session not found"));

        Message userMessage = messageRepository.save(
                Message.builder()
                        .session(session)
                        .role("USER")
                        .content(question)
                        .build()
        );

        Message assistantMessage = messageRepository.save(
                Message.builder()
                        .session(session)
                        .role("ASSISTANT")
                        .content(response.getAnswer())
                        .build()
        );

        List<Citation> citations = response.getCitations() == null
                ? Collections.emptyList()
                : response.getCitations();

        Set<Long> requestedChunkIds = citations.stream()
                .map(Citation::getChunkId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (!requestedChunkIds.isEmpty()) {
            Map<Long, DocumentChunk> chunksById =
                    chunkRepository.findAllById(requestedChunkIds)
                            .stream()
                            .collect(Collectors.toMap(
                                    DocumentChunk::getId,
                                    Function.identity()
                            ));

            List<MessageSource> sources = new ArrayList<>();

            for (Citation citation : citations) {
                Long chunkId = citation.getChunkId();
                if (chunkId == null) {
                    continue;
                }

                DocumentChunk chunk = chunksById.get(chunkId);
                if (chunk == null) {
                    continue;
                }

                // Defense in depth: only persist sources from this user's documents.
                if (chunk.getDocument() == null
                        || chunk.getDocument().getUser() == null
                        || !Objects.equals(
                                chunk.getDocument().getUser().getId(), userId)) {
                    continue;
                }

                sources.add(MessageSource.builder()
                        .message(assistantMessage)
                        .chunk(chunk)
                        .similarityScore(citation.getRrfScore())
                        .build());
            }

            messageSourceRepository.saveAll(sources);
        }

        session.setUpdatedAt(LocalDateTime.now());
        sessionRepository.save(session);

        response.setSessionId(session.getId());
        response.setUserMessageId(userMessage.getId());
        response.setAssistantMessageId(assistantMessage.getId());

        return response;
    }
}
