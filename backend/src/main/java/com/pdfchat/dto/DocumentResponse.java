package com.pdfchat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pdfchat.entity.Document;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DocumentResponse(
        Long id,
        String originalFilename,
        Integer pageCount,
        String status,
        Long fileSize,
        Integer chunkCount,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static DocumentResponse from(Document doc) {
        return from(doc, null);
    }

    public static DocumentResponse from(Document doc, Integer chunkCount) {
        if (doc == null) {
            return null;
        }
        return DocumentResponse.builder()
                .id(doc.getId())
                .originalFilename(doc.getOriginalFilename())
                .pageCount(doc.getPageCount())
                .status(doc.getStatus())
                .fileSize(doc.getFileSize())
                .chunkCount(chunkCount != null && chunkCount > 0 ? chunkCount : null)
                .errorMessage(doc.getErrorMessage())
                .createdAt(doc.getCreatedAt())
                .updatedAt(doc.getUpdatedAt())
                .build();
    }
}
