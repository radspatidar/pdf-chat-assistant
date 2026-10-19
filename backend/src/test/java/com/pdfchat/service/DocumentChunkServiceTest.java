package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.entity.DocumentChunk;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.DocumentChunkVectorRepository;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.service.chunking.PageChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentChunkServiceTest {

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private DocumentChunkRepository chunkRepository;
    @Mock
    private DocumentChunkVectorRepository chunkVectorRepository;

    @InjectMocks
    private DocumentChunkService documentChunkService;

    private Document testDocument;

    @BeforeEach
    void setUp() {
        testDocument = new Document();
        testDocument.setId(42L);
        testDocument.setOriginalFilename("test.pdf");
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException when chunk count does not match embedding count")
    void shouldThrowOnSizeMismatch() {
        List<PageChunk> chunks = List.of(new PageChunk(0, 1, "Content"));
        List<EmbeddingService.ChunkEmbedding> embeddings = List.of();

        assertThatThrownBy(() -> documentChunkService.replaceChunksWithEmbeddings(
                42L, chunks, embeddings, "model", 384))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Mismatch between chunk count");
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException when document is not found")
    void shouldThrowWhenDocumentNotFound() {
        when(documentRepository.findById(99L)).thenReturn(Optional.empty());

        List<PageChunk> chunks = List.of(new PageChunk(0, 1, "Content"));
        List<EmbeddingService.ChunkEmbedding> embeddings = List.of(
                new EmbeddingService.ChunkEmbedding(new float[]{0.1f}, 5));

        assertThatThrownBy(() -> documentChunkService.replaceChunksWithEmbeddings(
                99L, chunks, embeddings, "model", 384))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Document not found with id: 99");
    }

    @Test
    @DisplayName("Should atomically delete existing chunks and persist new sequential chunks with vector updates")
    void shouldPersistSequentialChunksAndVectors() {
        when(documentRepository.findById(42L)).thenReturn(Optional.of(testDocument));

        List<PageChunk> chunks = List.of(
                new PageChunk(0, 1, "First chunk text"),
                new PageChunk(1, 1, "Second chunk text"),
                new PageChunk(2, 2, "Third chunk on page 2")
        );

        float[] vector = new float[]{0.1f, -0.2f};
        List<EmbeddingService.ChunkEmbedding> embeddings = List.of(
                new EmbeddingService.ChunkEmbedding(vector, 10),
                new EmbeddingService.ChunkEmbedding(vector, 12),
                new EmbeddingService.ChunkEmbedding(vector, 15)
        );

        when(chunkRepository.save(any(DocumentChunk.class))).thenAnswer(inv -> {
            DocumentChunk entity = inv.getArgument(0);
            entity.setId((long) (entity.getChunkIndex() + 100));
            return entity;
        });

        List<DocumentChunk> saved = documentChunkService.replaceChunksWithEmbeddings(
                42L, chunks, embeddings, "intfloat/multilingual-e5-small", 384);

        // Verify previous chunks deleted (atomic replacement)
        verify(chunkRepository).deleteByDocumentId(42L);

        // Verify all 3 saved with sequential indexes
        assertThat(saved).hasSize(3);
        for (int i = 0; i < saved.size(); i++) {
            assertThat(saved.get(i).getChunkIndex()).isEqualTo(i);
            assertThat(saved.get(i).getContent()).isEqualTo(chunks.get(i).content());
            assertThat(saved.get(i).getPageNumber()).isEqualTo(chunks.get(i).pageNumber());
            assertThat(saved.get(i).getTokenCount()).isEqualTo(embeddings.get(i).tokenCount());
        }

        // Verify vector repository updated 3 times with chunk IDs
        verify(chunkVectorRepository, times(3)).updateEmbedding(
                anyLong(), eq(vector), eq("intfloat/multilingual-e5-small"), eq(384), anyInt());
    }
}
