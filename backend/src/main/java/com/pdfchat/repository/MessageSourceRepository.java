package com.pdfchat.repository;

import com.pdfchat.entity.MessageSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface MessageSourceRepository
        extends JpaRepository<MessageSource, Long> {

    List<MessageSource> findByMessage_Id(Long messageId);

    List<MessageSource> findByMessage_IdIn(
            Collection<Long> messageIds);
}
