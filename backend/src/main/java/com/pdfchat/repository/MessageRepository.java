package com.pdfchat.repository;

import com.pdfchat.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository
        extends JpaRepository<Message, Long> {

    Page<Message> findBySession_IdOrderByCreatedAtAscIdAsc(
            Long sessionId, Pageable pageable);

    long countBySession_Id(Long sessionId);
}
