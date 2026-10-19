package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.entity.DocumentChunk;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.DocumentChunkVectorRepository;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.service.chunking.PageChunk;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentChunkService {

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final DocumentChunkVectorRepository chunkVectorRepository;

    @Transactional
    public List<DocumentChunk> replaceChunksWithEmbeddings(
            Long documentId,
            List<PageChunk> pageChunks,
            List<EmbeddingService.ChunkEmbedding> embeddings,
            String model,
            int dimensions
    ) {
        if (pageChunks.size() != embeddings.size()) {
            throw new IllegalArgumentException("Mismatch between chunk count (" +
                    pageChunks.size() + ") and embedding count (" + embeddings.size() + ")");
        }

        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found with id: " + documentId));

        // Atomically delete previous chunks inside transaction
        chunkRepository.deleteByDocumentId(documentId);

        List<DocumentChunk> savedEntities = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (int i = 0; i < pageChunks.size(); i++) {
            PageChunk pageChunk = pageChunks.get(i);
            EmbeddingService.ChunkEmbedding chunkEmbedding = embeddings.get(i);

            DocumentChunk chunk = new DocumentChunk();
            chunk.setDocument(document);
            chunk.setChunkIndex(pageChunk.chunkIndex());
            chunk.setContent(pageChunk.content());
            chunk.setPageNumber(pageChunk.pageNumber());
            chunk.setTokenCount(chunkEmbedding.tokenCount());
            chunk.setEmbeddingModel(model);
            chunk.setEmbeddingDimensions(dimensions);
            chunk.setEmbeddingCreatedAt(now);

            DocumentChunk savedChunk = chunkRepository.save(chunk);

            // Update pgvector column with the vector literal
            chunkVectorRepository.updateEmbedding(
                    savedChunk.getId(),
                    chunkEmbedding.embedding(),
                    model,
                    dimensions,
                    chunkEmbedding.tokenCount()
            );

            savedEntities.add(savedChunk);
        }

        log.info("Atomically replaced {} chunks with embeddings for document id={}", savedEntities.size(), documentId);
        return savedEntities;
    }
}
