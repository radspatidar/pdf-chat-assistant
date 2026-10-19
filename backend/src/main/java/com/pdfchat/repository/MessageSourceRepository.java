package com.pdfchat.repository;

import com.pdfchat.entity.MessageSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageSourceRepository
        extends JpaRepository<MessageSource, Long> {

    List<MessageSource> findByMessageId(Long messageId);
}
