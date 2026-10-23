package com.pdfchat.dto;

import java.time.LocalDateTime;
import java.util.List;

public record MessageHistoryResponse(
        Long id,
        String role,
        String content,
        LocalDateTime createdAt,
        List<SourceReference> sources
) {
    public record SourceReference(
            Long chunkId,
            Long documentId,
            String filename,
            Integer pageNumber,
            Integer chunkIndex,
            Double retrievalScore
    ) {}
}
