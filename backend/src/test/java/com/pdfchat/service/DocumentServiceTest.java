package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.event.DocumentUploadEvent;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.DocumentChunkVectorRepository;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private DocumentChunkRepository chunkRepository;
    @Mock
    private DocumentChunkVectorRepository chunkVectorRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CloudinaryService cloudinaryService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private DocumentService documentService;

    private User testUser;
    private byte[] validPdfBytes;

    @BeforeEach
    void setUp() throws IOException {
        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("test@pdfchat.com");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Valid PDF test text.");
                stream.endText();
            }
            doc.save(out);
        }
        validPdfBytes = out.toByteArray();
    }

    @Nested
    @DisplayName("PDF Validation Tests")
    class ValidationTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException when file is null or empty")
        void shouldThrowOnEmptyFile() {
            MockMultipartFile emptyFile = new MockMultipartFile("file", "test.pdf", "application/pdf", new byte[0]);

            assertThatThrownBy(() -> documentService.uploadDocument(emptyFile, 1L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("cannot be empty");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when content type is not PDF")
        void shouldThrowOnInvalidContentType() {
            MockMultipartFile textFile = new MockMultipartFile("file", "test.txt", "text/plain", "Hello".getBytes());

            assertThatThrownBy(() -> documentService.uploadDocument(textFile, 1L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Only PDF files are allowed");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when magic bytes are invalid")
        void shouldThrowOnInvalidMagicBytes() {
            MockMultipartFile badBytesFile = new MockMultipartFile("file", "test.pdf", "application/pdf", "HELLO_NOT_A_PDF".getBytes());

            assertThatThrownBy(() -> documentService.uploadDocument(badBytesFile, 1L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid file signature");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when PDF is encrypted")
        void shouldThrowOnEncryptedPdf() throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (PDDocument doc = new PDDocument()) {
                PDPage page = new PDPage();
                doc.addPage(page);
                AccessPermission ap = new AccessPermission();
                StandardProtectionPolicy spp = new StandardProtectionPolicy("ownerpass", "userpass", ap);
                doc.protect(spp);
                doc.save(out);
            }

            MockMultipartFile encryptedFile = new MockMultipartFile("file", "secret.pdf", "application/pdf", out.toByteArray());

            assertThatThrownBy(() -> documentService.uploadDocument(encryptedFile, 1L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Encrypted or password-protected");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when PDF has 0 pages")
        void shouldThrowOnZeroPagesPdf() throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (PDDocument doc = new PDDocument()) {
                doc.save(out);
            }

            MockMultipartFile zeroPageFile = new MockMultipartFile("file", "zero.pdf", "application/pdf", out.toByteArray());

            assertThatThrownBy(() -> documentService.uploadDocument(zeroPageFile, 1L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("contains 0 pages");
        }
    }

    @Nested
    @DisplayName("User and Duplicate Detection Tests")
    class IngestionWorkflowTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException when user is not found")
        void shouldThrowWhenUserNotFound() {
            MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", validPdfBytes);
            when(userRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> documentService.uploadDocument(file, 99L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("User not found with id: 99");
        }

        @Test
        @DisplayName("Should return existing document when duplicate PDF is already COMPLETED")
        void shouldReturnExistingWhenDuplicateCompleted() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", validPdfBytes);
            when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

            Document existingDoc = new Document();
            existingDoc.setId(5L);
            existingDoc.setStatus("COMPLETED");

            when(documentRepository.findByUserIdAndSha256(eq(1L), any())).thenReturn(Optional.of(existingDoc));

            Document result = documentService.uploadDocument(file, 1L);

            assertThat(result.getId()).isEqualTo(5L);
            assertThat(result.getStatus()).isEqualTo("COMPLETED");
            verifyNoInteractions(cloudinaryService);
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("Should retry processing when duplicate PDF previously FAILED")
        void shouldRetryProcessingWhenDuplicateFailed() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", validPdfBytes);
            when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

            Document failedDoc = new Document();
            failedDoc.setId(5L);
            failedDoc.setStatus("FAILED");
            failedDoc.setErrorMessage("Prior failure");

            when(documentRepository.findByUserIdAndSha256(eq(1L), any())).thenReturn(Optional.of(failedDoc));
            when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Document result = documentService.uploadDocument(file, 1L);

            assertThat(result.getStatus()).isEqualTo("PROCESSING");
            assertThat(result.getErrorMessage()).isNull();
            verify(eventPublisher).publishEvent(any(DocumentUploadEvent.class));
            verifyNoInteractions(cloudinaryService);
        }

        @Test
        @DisplayName("Should upload to Cloudinary, save Document and publish event on fresh valid upload")
        void shouldUploadFreshDocumentSuccessfully() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", validPdfBytes);
            when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
            when(documentRepository.findByUserIdAndSha256(eq(1L), any())).thenReturn(Optional.empty());

            when(cloudinaryService.uploadPdf(file)).thenReturn(Map.of(
                    "public_id", "pub_123",
                    "secure_url", "https://res.cloudinary.com/test.pdf"
            ));

            when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
                Document doc = invocation.getArgument(0);
                doc.setId(10L);
                return doc;
            });

            Document result = documentService.uploadDocument(file, 1L);

            assertThat(result.getId()).isEqualTo(10L);
            assertThat(result.getStoragePublicId()).isEqualTo("pub_123");
            assertThat(result.getStorageUrl()).isEqualTo("https://res.cloudinary.com/test.pdf");
            assertThat(result.getStatus()).isEqualTo("PROCESSING");

            verify(eventPublisher).publishEvent(any(DocumentUploadEvent.class));
        }

        @Test
        @DisplayName("Should handle Cloudinary failure gracefully and not save to database")
        void shouldHandleCloudinaryFailure() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", validPdfBytes);
            when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
            when(documentRepository.findByUserIdAndSha256(eq(1L), any())).thenReturn(Optional.empty());
            when(cloudinaryService.uploadPdf(file)).thenThrow(new IOException("Cloudinary timeout"));

            assertThatThrownBy(() -> documentService.uploadDocument(file, 1L))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Failed to upload document to cloud storage");

            verify(documentRepository, never()).save(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("Should cleanup Cloudinary asset and return existing document on concurrent unique constraint violation")
        void shouldCleanupCloudinaryOnDataIntegrityViolation() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", validPdfBytes);
            when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

            // Initial check says not present
            when(documentRepository.findByUserIdAndSha256(eq(1L), any()))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(Document.builder().id(99L).status("PROCESSING").build()));

            when(cloudinaryService.uploadPdf(file)).thenReturn(Map.of(
                    "public_id", "pub_concurrent",
                    "secure_url", "https://res.cloudinary.com/test.pdf"
            ));

            when(documentRepository.save(any(Document.class)))
                    .thenThrow(new DataIntegrityViolationException("Duplicate key violation"));

            Document result = documentService.uploadDocument(file, 1L);

            assertThat(result.getId()).isEqualTo(99L);
            verify(cloudinaryService).deleteFile("pub_concurrent");
        }
    }
}
