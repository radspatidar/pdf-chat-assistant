package com.pdfchat.repository;

import com.pdfchat.entity.ChatSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ChatSessionRepository
        extends JpaRepository<ChatSession, Long> {

    Page<ChatSession> findByUser_IdOrderByUpdatedAtDesc(
            Long userId, Pageable pageable);

    Optional<ChatSession> findByIdAndUser_Id(
            Long sessionId, Long userId);
}
