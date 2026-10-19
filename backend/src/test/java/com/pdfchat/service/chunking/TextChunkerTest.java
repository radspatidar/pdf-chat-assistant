package com.pdfchat.service.chunking;

import com.pdfchat.service.pdf.PdfPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextChunkerTest {

    private TextChunker textChunker;

    @BeforeEach
    void setUp() {
        textChunker = new TextChunker();
    }

    @Nested
    @DisplayName("Input Validation Tests")
    class ValidationTests {

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t", "\n\n"})
        @DisplayName("Should throw IllegalArgumentException on null, empty, or blank text")
        void shouldThrowOnEmptyText(String input) {
            assertThatThrownBy(() -> textChunker.chunk(input))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Text cannot be empty");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when chunkSize <= 0")
        void shouldThrowOnInvalidChunkSize() {
            assertThatThrownBy(() -> textChunker.chunk("Valid text", 0, 0))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Chunk size must be greater than zero");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when overlap < 0")
        void shouldThrowOnNegativeOverlap() {
            assertThatThrownBy(() -> textChunker.chunk("Valid text", 100, -5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Overlap cannot be negative");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when overlap >= chunkSize")
        void shouldThrowOnOverlapExceedingChunkSize() {
            assertThatThrownBy(() -> textChunker.chunk("Valid text", 100, 100))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Overlap must be smaller than chunk size");
        }
    }

    @Nested
    @DisplayName("Boundary Resolution Tests")
    class BoundaryTests {

        @Test
        @DisplayName("Should split at paragraph boundary (\\n\\n) when available")
        void shouldSplitAtParagraphBoundary() {
            String p1 = "First paragraph content here.";
            String p2 = "Second paragraph content that follows.";
            String text = p1 + "\n\n" + p2;

            // Chunk size large enough for p1 + \n\n + some of p2, but should prefer \n\n
            int chunkSize = p1.length() + 10;
            int overlap = 5;

            List<TextChunk> chunks = textChunker.chunk(text, chunkSize, overlap);

            assertThat(chunks).isNotEmpty();
            assertThat(chunks.get(0).content()).isEqualTo(p1);
        }

        @Test
        @DisplayName("Should split at sentence boundary (. !) when no paragraph break exists")
        void shouldSplitAtSentenceBoundary() {
            String s1 = "This is sentence one.";
            String s2 = "This is sentence two.";
            String text = s1 + " " + s2;

            int chunkSize = s1.length() + 5;
            int overlap = 0;

            List<TextChunk> chunks = textChunker.chunk(text, chunkSize, overlap);

            assertThat(chunks).isNotEmpty();
            assertThat(chunks.get(0).content()).isEqualTo(s1);
        }

        @Test
        @DisplayName("Should fall back to whitespace boundary when no punctuation is near")
        void shouldSplitAtWhitespaceBoundary() {
            String text = "wordOne wordTwo wordThree wordFour wordFive";
            int chunkSize = 20; // Falls between wordTwo and wordThree
            int overlap = 0;

            List<TextChunk> chunks = textChunker.chunk(text, chunkSize, overlap);

            assertThat(chunks).isNotEmpty();
            assertThat(chunks.get(0).content()).doesNotContain("wordThree");
            assertThat(chunks.get(0).content()).endsWith("wordTwo");
        }
    }

    @Nested
    @DisplayName("Overlap Tests")
    class OverlapTests {

        @Test
        @DisplayName("Consecutive chunks should have overlapping content")
        void shouldContainOverlapBetweenChunks() {
            String text = "Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron.";
            int chunkSize = 35;
            int overlap = 15;

            List<TextChunk> chunks = textChunker.chunk(text, chunkSize, overlap);

            assertThat(chunks.size()).isGreaterThanOrEqualTo(2);
            for (int i = 0; i < chunks.size() - 1; i++) {
                TextChunk current = chunks.get(i);
                TextChunk next = chunks.get(i + 1);

                // Both chunks should have valid indexes
                assertThat(current.chunkIndex()).isEqualTo(i);
                assertThat(next.chunkIndex()).isEqualTo(i + 1);
                // Next chunk start offset must be less than current end offset
                assertThat(next.startOffset()).isLessThan(current.endOffset());
            }
        }
    }

    @Nested
    @DisplayName("Page Metadata Tests")
    class PageMetadataTests {

        @Test
        @DisplayName("Should map page numbers and sequential global chunk indices across pages")
        void shouldChunkPagesWithSequentialIndicesAndPageNumbers() {
            List<PdfPage> pages = List.of(
                    new PdfPage(1, "Page one has some preliminary text describing introductory concepts."),
                    new PdfPage(2, "Page two continues with advanced architecture and internal details."),
                    new PdfPage(3, "Page three finishes with summaries, conclusions, and references.")
            );

            List<PageChunk> pageChunks = textChunker.chunkPages(pages);

            assertThat(pageChunks).hasSizeGreaterThanOrEqualTo(3);

            // Verify sequential global indexes starting from 0
            for (int i = 0; i < pageChunks.size(); i++) {
                assertThat(pageChunks.get(i).chunkIndex()).isEqualTo(i);
                assertThat(pageChunks.get(i).content()).isNotBlank();
            }

            // Verify page numbers are preserved
            assertThat(pageChunks.stream().map(PageChunk::pageNumber))
                    .contains(1, 2, 3);
        }
    }
}
