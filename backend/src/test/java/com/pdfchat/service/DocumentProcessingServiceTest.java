package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.event.DocumentUploadEvent;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.service.chunking.PageChunk;
import com.pdfchat.service.chunking.TextChunker;
import com.pdfchat.service.pdf.PdfExtractionResult;
import com.pdfchat.service.pdf.PdfPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentProcessingServiceTest {

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private DocumentChunkService documentChunkService;
    @Mock
    private PdfExtractionService pdfExtractionService;
    @Mock
    private TextChunker textChunker;
    @Mock
    private EmbeddingService embeddingService;

    @TempDir
    Path tempDir;

    private DocumentProcessingService processingService;

    @BeforeEach
    void setUp() {
        processingService = new DocumentProcessingService(
                documentRepository,
                documentChunkService,
                pdfExtractionService,
                textChunker,
                embeddingService
        );
        ReflectionTestUtils.setField(processingService, "embeddingModel", "intfloat/multilingual-e5-small");
        ReflectionTestUtils.setField(processingService, "embeddingDimensions", 384);
    }

    @Test
    @DisplayName("Should successfully process document, extract, chunk, embed and set status to COMPLETED")
    void shouldProcessDocumentSuccessfully() throws IOException {
        Path tempFile = tempDir.resolve("sample.pdf");
        Files.writeString(tempFile, "Dummy PDF payload");

        Document doc = new Document();
        doc.setId(1L);
        doc.setStatus("PROCESSING");
        doc.setStorageUrl(tempFile.toUri().toString());
        doc.setOriginalFilename("sample.pdf");

        when(documentRepository.findById(1L)).thenReturn(Optional.of(doc));
        when(pdfExtractionService.extract(any(InputStream.class)))
                .thenReturn(new PdfExtractionResult(1, List.of(new PdfPage(1, "Sample extracted content"))));

        List<PageChunk> pageChunks = List.of(new PageChunk(0, 1, "Sample extracted content"));
        when(textChunker.chunkPages(any())).thenReturn(pageChunks);

        List<EmbeddingService.ChunkEmbedding> embeddings = List.of(
                new EmbeddingService.ChunkEmbedding(new float[]{0.1f}, 4)
        );
        when(embeddingService.getChunkEmbeddings(any(), eq("passage"))).thenReturn(embeddings);

        processingService.processDocument(1L);

        verify(documentChunkService).replaceChunksWithEmbeddings(
                eq(1L), eq(pageChunks), eq(embeddings), eq("intfloat/multilingual-e5-small"), eq(384));

        ArgumentCaptor<Document> docCaptor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, atLeastOnce()).save(docCaptor.capture());

        Document lastSaved = docCaptor.getValue();
        assertThat(lastSaved.getStatus()).isEqualTo("COMPLETED");
        assertThat(lastSaved.getErrorMessage()).isNull();
        assertThat(lastSaved.getPageCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should set status to FAILED when PDF has no extractable text (scanned / image-only)")
    void shouldFailWhenNoExtractableTextFound() throws IOException {
        Path tempFile = tempDir.resolve("scanned.pdf");
        Files.writeString(tempFile, "Scanned PDF image payload");

        Document doc = new Document();
        doc.setId(2L);
        doc.setStatus("PROCESSING");
        doc.setStorageUrl(tempFile.toUri().toString());

        when(documentRepository.findById(2L)).thenReturn(Optional.of(doc));
        when(pdfExtractionService.extract(any(InputStream.class)))
                .thenReturn(new PdfExtractionResult(3, Collections.emptyList()));

        processingService.processDocument(2L);

        verifyNoInteractions(textChunker);
        verifyNoInteractions(embeddingService);
        verifyNoInteractions(documentChunkService);

        ArgumentCaptor<Document> docCaptor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, atLeastOnce()).save(docCaptor.capture());

        Document lastSaved = docCaptor.getValue();
        assertThat(lastSaved.getStatus()).isEqualTo("FAILED");
        assertThat(lastSaved.getErrorMessage()).contains("no extractable text");
    }

    @Test
    @DisplayName("Should set status to FAILED when text chunker yields no chunks")
    void shouldFailWhenChunkerYieldsNoChunks() throws IOException {
        Path tempFile = tempDir.resolve("empty_chunks.pdf");
        Files.writeString(tempFile, "PDF payload");

        Document doc = new Document();
        doc.setId(3L);
        doc.setStatus("PROCESSING");
        doc.setStorageUrl(tempFile.toUri().toString());

        when(documentRepository.findById(3L)).thenReturn(Optional.of(doc));
        when(pdfExtractionService.extract(any(InputStream.class)))
                .thenReturn(new PdfExtractionResult(1, List.of(new PdfPage(1, "whitespace text"))));
        when(textChunker.chunkPages(any())).thenReturn(Collections.emptyList());

        processingService.processDocument(3L);

        ArgumentCaptor<Document> docCaptor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, atLeastOnce()).save(docCaptor.capture());

        Document lastSaved = docCaptor.getValue();
        assertThat(lastSaved.getStatus()).isEqualTo("FAILED");
        assertThat(lastSaved.getErrorMessage()).contains("usable content chunks");
    }

    @Test
    @DisplayName("Should set status to FAILED when storage download throws exception")
    void shouldFailWhenDownloadFails() {
        Document doc = new Document();
        doc.setId(4L);
        doc.setStatus("PROCESSING");
        doc.setStorageUrl("http://invalid-host-name-pdf-chat-test.invalid/doc.pdf");

        when(documentRepository.findById(4L)).thenReturn(Optional.of(doc));

        processingService.processDocument(4L);

        ArgumentCaptor<Document> docCaptor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, atLeastOnce()).save(docCaptor.capture());

        Document lastSaved = docCaptor.getValue();
        assertThat(lastSaved.getStatus()).isEqualTo("FAILED");
        assertThat(lastSaved.getErrorMessage()).isNotNull();
    }

    @Test
    @DisplayName("Should trigger processDocument via event listener method onDocumentUploaded")
    void shouldHandleDocumentUploadEvent() throws IOException {
        Path tempFile = tempDir.resolve("event_test.pdf");
        Files.writeString(tempFile, "PDF text");

        Document doc = new Document();
        doc.setId(5L);
        doc.setStatus("PROCESSING");
        doc.setStorageUrl(tempFile.toUri().toString());

        when(documentRepository.findById(5L)).thenReturn(Optional.of(doc));
        when(pdfExtractionService.extract(any()))
                .thenReturn(new PdfExtractionResult(1, List.of(new PdfPage(1, "Text"))));
        when(textChunker.chunkPages(any())).thenReturn(List.of(new PageChunk(0, 1, "Text")));
        when(embeddingService.getChunkEmbeddings(any(), eq("passage")))
                .thenReturn(List.of(new EmbeddingService.ChunkEmbedding(new float[]{0.1f}, 2)));

        processingService.onDocumentUploaded(new DocumentUploadEvent(5L));

        verify(documentRepository, atLeastOnce()).save(argThat(d -> "COMPLETED".equals(d.getStatus())));
    }
}
