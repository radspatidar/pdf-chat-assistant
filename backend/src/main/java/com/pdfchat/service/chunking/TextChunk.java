package com.pdfchat.service.chunking;

public record TextChunk(
        int chunkIndex,
        String content,
        int startOffset,
        int endOffset
) {
}
