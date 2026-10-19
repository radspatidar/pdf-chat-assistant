package com.pdfchat.service.chunking;

public record PageChunk(
        int chunkIndex,
        int pageNumber,
        String content
) {
}
