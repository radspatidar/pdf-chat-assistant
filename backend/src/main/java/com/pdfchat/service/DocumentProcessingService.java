package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.service.chunking.PageChunk;
import com.pdfchat.service.chunking.TextChunker;
import com.pdfchat.service.pdf.PdfExtractionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import com.pdfchat.event.DocumentUploadEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class DocumentProcessingService {

    private final DocumentRepository documentRepository;
    private final DocumentChunkService documentChunkService;
    private final PdfExtractionService pdfExtractionService;
    private final TextChunker textChunker;
    private final EmbeddingService embeddingService;

    @Value("${embedding.model}")
    private String embeddingModel;

    @Value("${embedding.dimensions}")
    private int embeddingDimensions;

    public DocumentProcessingService(
            DocumentRepository documentRepository,
            DocumentChunkService documentChunkService,
            PdfExtractionService pdfExtractionService,
            TextChunker textChunker,
            EmbeddingService embeddingService
    ) {
        this.documentRepository = documentRepository;
        this.documentChunkService = documentChunkService;
        this.pdfExtractionService = pdfExtractionService;
        this.textChunker = textChunker;
        this.embeddingService = embeddingService;
    }

    @org.springframework.scheduling.annotation.Async("documentTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDocumentUploaded(DocumentUploadEvent event) {
        log.info("Transaction committed successfully. Starting background processing for document id={}",
                event.documentId());
        processDocument(event.documentId());
    }

    public void processDocument(Long documentId) {
        Document document = documentRepository.findById(documentId).orElse(null);
        if (document == null) {
            log.warn("Document with id {} was not found for background processing", documentId);
            return;
        }

        log.info("Starting background processing for document id={}, filename='{}'",
                documentId, document.getOriginalFilename());

        try {
            // 1. Download PDF from Cloudinary URL
            try (InputStream inputStream = URI.create(document.getStorageUrl()).toURL().openStream()) {

                // 2. Extract pages with Apache PDFBox
                PdfExtractionResult extraction = pdfExtractionService.extract(inputStream);
                document.setPageCount(extraction.pageCount());
                documentRepository.save(document);

                // Check for empty or image-only/scanned PDFs
                if (extraction.pages() == null || extraction.pages().isEmpty()) {
                    log.warn("Document id={} has {} pages but 0 extractable text pages (scanned/image-only)",
                            documentId, extraction.pageCount());
                    document.setStatus("FAILED");
                    document.setErrorMessage("PDF contains no extractable text. The file may be scanned, image-only, or empty.");
                    documentRepository.save(document);
                    return;
                }

                // 3. Chunk the pages with sentence & paragraph awareness
                List<PageChunk> pageChunks = textChunker.chunkPages(extraction.pages());
                if (pageChunks.isEmpty()) {
                    log.warn("Document id={} produced 0 chunks after text chunking", documentId);
                    document.setStatus("FAILED");
                    document.setErrorMessage("Text extraction did not yield any usable content chunks.");
                    documentRepository.save(document);
                    return;
                }

                log.info("Document id={} extracted {} pages into {} raw chunks. Generating embeddings...",
                        documentId, extraction.pageCount(), pageChunks.size());

                // 4. Batch embed in-memory (staging embeddings before any database replacement)
                int batchSize = 64;
                List<EmbeddingService.ChunkEmbedding> allEmbeddings = new ArrayList<>();

                for (int i = 0; i < pageChunks.size(); i += batchSize) {
                    List<PageChunk> batch = pageChunks.subList(i, Math.min(i + batchSize, pageChunks.size()));
                    List<String> texts = batch.stream().map(PageChunk::content).toList();

                    List<EmbeddingService.ChunkEmbedding> batchEmbeddings =
                            embeddingService.getChunkEmbeddings(texts, "passage");

                    allEmbeddings.addAll(batchEmbeddings);
                }

                if (allEmbeddings.size() != pageChunks.size()) {
                    throw new IllegalStateException("Embedding count (" + allEmbeddings.size() +
                            ") does not match chunk count (" + pageChunks.size() + ")");
                }

                // 5. Atomically replace chunks and vectors inside a single transaction
                documentChunkService.replaceChunksWithEmbeddings(
                        documentId,
                        pageChunks,
                        allEmbeddings,
                        embeddingModel,
                        embeddingDimensions
                );

                // 6. Mark document as completed
                document.setStatus("COMPLETED");
                document.setErrorMessage(null);
                documentRepository.save(document);

                log.info("Successfully completed processing for document id={} ({} chunks stored)",
                        documentId, allEmbeddings.size());
            }
        } catch (Exception e) {
            log.error("Failed to process document id={}: {}", documentId, e.getMessage(), e);
            document.setStatus("FAILED");
            document.setErrorMessage(e.getMessage() != null ? e.getMessage() : "Unknown error during document processing");
            documentRepository.save(document);
        }
    }
}
