package com.pdfchat.service;

import com.pdfchat.dto.ChatSessionResponse;
import com.pdfchat.dto.MessageHistoryResponse;
import com.pdfchat.dto.PagedResponse;
import com.pdfchat.entity.*;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.ChatSessionRepository;
import com.pdfchat.repository.MessageRepository;
import com.pdfchat.repository.MessageSourceRepository;
import com.pdfchat.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatSessionServiceTest {

    @Mock
    private ChatSessionRepository sessionRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private MessageSourceRepository messageSourceRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ChatSessionService chatSessionService;

    private User testUser;
    private ChatSession testSession;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .email("test@pdfchat.com")
                .name("Test User")
                .build();

        testSession = ChatSession.builder()
                .id(10L)
                .user(testUser)
                .title("Initial Chat")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("createSession should persist new session with default title when title is blank")
    void createSessionWithDefaultTitle() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(sessionRepository.save(any(ChatSession.class))).thenAnswer(inv -> {
            ChatSession s = inv.getArgument(0);
            s.setId(10L);
            return s;
        });

        ChatSessionResponse response = chatSessionService.createSession(1L, "  ");

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.title()).isEqualTo("New chat");
    }

    @Test
    @DisplayName("listSessions should return paginated session responses with message count")
    void listSessions() {
        Page<ChatSession> sessionPage = new PageImpl<>(List.of(testSession));
        when(sessionRepository.findByUser_IdOrderByUpdatedAtDesc(eq(1L), any(Pageable.class)))
                .thenReturn(sessionPage);
        when(messageRepository.countBySession_Id(10L)).thenReturn(4L);

        PagedResponse<ChatSessionResponse> pagedResponse = chatSessionService.listSessions(1L, 0, 10);

        assertThat(pagedResponse.content()).hasSize(1);
        assertThat(pagedResponse.content().get(0).title()).isEqualTo("Initial Chat");
        assertThat(pagedResponse.content().get(0).messageCount()).isEqualTo(4L);
    }

    @Test
    @DisplayName("requireOwnedSession should throw ResourceNotFoundException for unowned session")
    void requireOwnedSessionThrowsWhenUnowned() {
        when(sessionRepository.findByIdAndUser_Id(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatSessionService.requireOwnedSession(99L, 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Chat session not found");
    }

    @Test
    @DisplayName("renameSession should update title and timestamp")
    void renameSession() {
        when(sessionRepository.findByIdAndUser_Id(10L, 1L)).thenReturn(Optional.of(testSession));
        when(sessionRepository.save(any(ChatSession.class))).thenAnswer(inv -> inv.getArgument(0));

        ChatSessionResponse response = chatSessionService.renameSession(10L, 1L, "Updated Title");

        assertThat(response.title()).isEqualTo("Updated Title");
        verify(sessionRepository).save(testSession);
    }

    @Test
    @DisplayName("deleteSession should delete session entity and rely on database cascading")
    void deleteSession() {
        when(sessionRepository.findByIdAndUser_Id(10L, 1L)).thenReturn(Optional.of(testSession));

        chatSessionService.deleteSession(10L, 1L);

        verify(sessionRepository).delete(testSession);
    }

    @Test
    @DisplayName("getMessages should load chronological messages and link corresponding message sources")
    void getMessagesWithSources() {
        when(sessionRepository.findByIdAndUser_Id(10L, 1L)).thenReturn(Optional.of(testSession));

        Message userMsg = Message.builder()
                .id(101L)
                .session(testSession)
                .role("USER")
                .content("What is Spring Boot?")
                .createdAt(LocalDateTime.now().minusMinutes(2))
                .build();

        Message assistantMsg = Message.builder()
                .id(102L)
                .session(testSession)
                .role("ASSISTANT")
                .content("Spring Boot makes creating Spring applications easy.")
                .createdAt(LocalDateTime.now().minusMinutes(1))
                .build();

        Page<Message> messagePage = new PageImpl<>(List.of(userMsg, assistantMsg));
        when(messageRepository.findBySession_IdOrderByCreatedAtAscIdAsc(eq(10L), any(Pageable.class)))
                .thenReturn(messagePage);

        Document doc = Document.builder().id(20L).originalFilename("spring.pdf").build();
        DocumentChunk chunk = DocumentChunk.builder().id(300L).document(doc).pageNumber(2).chunkIndex(1).build();

        MessageSource source = MessageSource.builder()
                .id(1L)
                .message(assistantMsg)
                .chunk(chunk)
                .similarityScore(0.045)
                .build();

        when(messageSourceRepository.findByMessage_IdIn(List.of(101L, 102L)))
                .thenReturn(List.of(source));

        PagedResponse<MessageHistoryResponse> response = chatSessionService.getMessages(10L, 1L, 0, 50);

        assertThat(response.content()).hasSize(2);
        assertThat(response.content().get(0).role()).isEqualTo("USER");
        assertThat(response.content().get(0).sources()).isEmpty();

        assertThat(response.content().get(1).role()).isEqualTo("ASSISTANT");
        assertThat(response.content().get(1).sources()).hasSize(1);
        assertThat(response.content().get(1).sources().get(0).filename()).isEqualTo("spring.pdf");
        assertThat(response.content().get(1).sources().get(0).retrievalScore()).isEqualTo(0.045);
    }
}
