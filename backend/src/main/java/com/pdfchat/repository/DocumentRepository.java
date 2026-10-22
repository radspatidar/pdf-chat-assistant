package com.pdfchat.repository;

import com.pdfchat.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByUserId(Long userId);

    boolean existsByUserIdAndSha256(Long userId, String sha256);

    Optional<Document> findByUserIdAndSha256(Long userId, String sha256);

    List<Document> findByStatus(String status);

    boolean existsByUserIdAndStatus(Long userId, String status);
}
