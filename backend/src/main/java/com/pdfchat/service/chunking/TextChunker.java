package com.pdfchat.service.chunking;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class TextChunker {

    // Targets 350-400 tokens conservative range to safely remain under E5's 512-token limit
    private static final int DEFAULT_CHUNK_SIZE = 800;
    private static final int DEFAULT_OVERLAP = 150;
    public static final int MAX_SAFE_CHUNK_CHARS = 1200;

    public List<TextChunk> chunk(String text) {
        return chunk(
                text,
                DEFAULT_CHUNK_SIZE,
                DEFAULT_OVERLAP
        );
    }

    public List<TextChunk> chunk(
            String text,
            int chunkSize,
            int overlap
    ) {

        validateInput(text, chunkSize, overlap);

        String normalizedText = normalizeText(text);

        List<TextChunk> chunks = new ArrayList<>();

        int textLength = normalizedText.length();
        int start = 0;
        int chunkIndex = 0;

        while (start < textLength) {

            int targetEnd = Math.min(
                    start + chunkSize,
                    textLength
            );

            int end = findBestBoundary(
                    normalizedText,
                    start,
                    targetEnd
            );

            if (end <= start) {
                end = targetEnd;
            }

            String content = normalizedText
                    .substring(start, end)
                    .trim();

            if (!content.isBlank()) {

                chunks.add(
                        new TextChunk(
                                chunkIndex++,
                                content,
                                start,
                                end
                        )
                );
            }

            if (end >= textLength) {
                break;
            }

            int nextStart = end - overlap;

            start = Math.max(
                    nextStart,
                    start + 1
            );
        }

        return chunks;
    }

    public List<PageChunk> chunkPages(
            List<com.pdfchat.service.pdf.PdfPage> pages
    ) {

        List<PageChunk> result = new ArrayList<>();

        int globalChunkIndex = 0;

        for (var page : pages) {

            List<TextChunk> chunks =
                    chunk(page.text());

            for (TextChunk chunk : chunks) {

                result.add(
                        new PageChunk(
                                globalChunkIndex++,
                                page.pageNumber(),
                                chunk.content()
                        )
                );
            }
        }

        return result;
    }

    private int findBestBoundary(
            String text,
            int start,
            int targetEnd
    ) {

        if (targetEnd >= text.length()) {
            return text.length();
        }

        // Prefer paragraph boundary.
        int paragraphBoundary =
                text.lastIndexOf("\n\n", targetEnd);

        if (paragraphBoundary > start) {
            return paragraphBoundary;
        }

        // Then prefer sentence boundary.
        int sentenceBoundary =
                findSentenceBoundary(
                        text,
                        start,
                        targetEnd
                );

        if (sentenceBoundary > start) {
            return sentenceBoundary;
        }

        // Finally use whitespace boundary.
        int whitespaceBoundary =
                text.lastIndexOf(
                        ' ',
                        targetEnd
                );

        if (whitespaceBoundary > start) {
            return whitespaceBoundary;
        }

        return targetEnd;
    }

    private int findSentenceBoundary(
            String text,
            int start,
            int end
    ) {

        for (int i = end - 1; i > start; i--) {

            char current = text.charAt(i);

            if ((current == '.' ||
                    current == '!' ||
                    current == '?') &&
                    i + 1 < text.length() &&
                    Character.isWhitespace(
                            text.charAt(i + 1)
                    )) {

                return i + 1;
            }
        }

        return -1;
    }

    private String normalizeText(String text) {

        return text
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\n{3,}", "\n\n")
                .trim();
    }

    private void validateInput(
            String text,
            int chunkSize,
            int overlap
    ) {

        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(
                    "Text cannot be empty"
            );
        }

        if (chunkSize <= 0) {
            throw new IllegalArgumentException(
                    "Chunk size must be greater than zero"
            );
        }

        if (overlap < 0) {
            throw new IllegalArgumentException(
                    "Overlap cannot be negative"
            );
        }

        if (overlap >= chunkSize) {
            throw new IllegalArgumentException(
                    "Overlap must be smaller than chunk size"
            );
        }
    }
}
