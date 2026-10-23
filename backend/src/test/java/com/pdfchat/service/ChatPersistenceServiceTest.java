package com.pdfchat.service;

import com.pdfchat.dto.ChatResponse;
import com.pdfchat.dto.Citation;
import com.pdfchat.entity.*;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.ChatSessionRepository;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.MessageRepository;
import com.pdfchat.repository.MessageSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatPersistenceServiceTest {

    @Mock
    private ChatSessionRepository sessionRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private MessageSourceRepository messageSourceRepository;

    @Mock
    private DocumentChunkRepository chunkRepository;

    @InjectMocks
    private ChatPersistenceService chatPersistenceService;

    private User testUser;
    private ChatSession testSession;

    @BeforeEach
    void setUp() {
        testUser = User.builder().id(1L).email("user@pdfchat.com").build();
        testSession = ChatSession.builder()
                .id(5L)
                .user(testUser)
                .title("Test session")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("persistExchange should save user & assistant messages, citation sources, and populate response IDs")
    void persistExchangeSuccessfully() {
        when(sessionRepository.findByIdAndUser_Id(5L, 1L)).thenReturn(Optional.of(testSession));

        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            if ("USER".equals(m.getRole())) {
                m.setId(101L);
            } else {
                m.setId(102L);
            }
            return m;
        });

        Document doc = Document.builder().id(10L).user(testUser).originalFilename("guide.pdf").build();
        DocumentChunk chunk = DocumentChunk.builder().id(50L).document(doc).pageNumber(1).chunkIndex(0).build();

        Citation citation = Citation.builder()
                .chunkId(50L)
                .documentId(10L)
                .filename("guide.pdf")
                .pageNumber(1)
                .chunkIndex(0)
                .rrfScore(0.045)
                .build();

        ChatResponse response = ChatResponse.builder()
                .query("What is DI?")
                .answer("DI is dependency injection")
                .citations(List.of(citation))
                .grounded(true)
                .retrievedChunksCount(1)
                .build();

        when(chunkRepository.findAllById(any())).thenReturn(List.of(chunk));

        ChatResponse result = chatPersistenceService.persistExchange(5L, 1L, "What is DI?", response);

        assertThat(result.getSessionId()).isEqualTo(5L);
        assertThat(result.getUserMessageId()).isEqualTo(101L);
        assertThat(result.getAssistantMessageId()).isEqualTo(102L);

        ArgumentCaptor<List<MessageSource>> sourcesCaptor = ArgumentCaptor.forClass(List.class);
        verify(messageSourceRepository).saveAll(sourcesCaptor.capture());
        List<MessageSource> savedSources = sourcesCaptor.getValue();
        assertThat(savedSources).hasSize(1);
        assertThat(savedSources.get(0).getChunk().getId()).isEqualTo(50L);
        assertThat(savedSources.get(0).getSimilarityScore()).isEqualTo(0.045);

        verify(sessionRepository).save(testSession);
    }

    @Test
    @DisplayName("persistExchange should skip citations that belong to other users as defense in depth")
    void persistExchangeSkipsAlienSources() {
        when(sessionRepository.findByIdAndUser_Id(5L, 1L)).thenReturn(Optional.of(testSession));

        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId(101L);
            return m;
        });

        User otherUser = User.builder().id(2L).email("other@pdfchat.com").build();
        Document otherDoc = Document.builder().id(99L).user(otherUser).build();
        DocumentChunk otherChunk = DocumentChunk.builder().id(77L).document(otherDoc).build();

        Citation citation = Citation.builder().chunkId(77L).rrfScore(0.05).build();

        ChatResponse response = ChatResponse.builder()
                .query("Question")
                .answer("Answer")
                .citations(List.of(citation))
                .build();

        when(chunkRepository.findAllById(any())).thenReturn(List.of(otherChunk));

        ChatResponse result = chatPersistenceService.persistExchange(5L, 1L, "Question", response);

        // Alien chunk should be skipped, so saveAll is called with empty list
        ArgumentCaptor<List<MessageSource>> sourcesCaptor = ArgumentCaptor.forClass(List.class);
        verify(messageSourceRepository).saveAll(sourcesCaptor.capture());
        assertThat(sourcesCaptor.getValue()).isEmpty();
    }

    @Test
    @DisplayName("persistExchange should throw 404 when session is not owned by user")
    void persistExchangeThrowsWhenSessionUnowned() {
        when(sessionRepository.findByIdAndUser_Id(99L, 1L)).thenReturn(Optional.empty());

        ChatResponse response = ChatResponse.builder().answer("Answer").build();

        assertThatThrownBy(() -> chatPersistenceService.persistExchange(99L, 1L, "Question", response))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Chat session not found");

        verifyNoInteractions(messageRepository);
        verifyNoInteractions(messageSourceRepository);
    }
}
