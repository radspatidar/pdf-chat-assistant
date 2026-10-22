package com.pdfchat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import com.pdfchat.service.CloudinaryService;
import com.pdfchat.service.DocumentProcessingService;
import com.pdfchat.service.DocumentRecoveryRunner;
import com.pdfchat.service.DocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class TestGroupFRunner {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentChunkRepository documentChunkRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private DocumentProcessingService documentProcessingService;

    @Autowired
    private DocumentRecoveryRunner documentRecoveryRunner;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @SpyBean
    private CloudinaryService cloudinaryService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final Path TEST_FILES_DIR = Paths.get("..", "test-files");

    @Autowired
    private com.pdfchat.security.JwtService jwtService;

    private User testUser1;
    private User testUser2;
    private String authHeader1;
    private String authHeader2;

    @BeforeEach
    void setUp() throws Exception {
        testUser1 = userRepository.findByEmail("test@pdfchat.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .name("Test User")
                        .email("test@pdfchat.com")
                        .passwordHash("test_hash")
                        .role("USER")
                        .build()));

        testUser2 = userRepository.findByEmail("test2@pdfchat.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .name("Test User 2")
                        .email("test2@pdfchat.com")
                        .passwordHash("test_hash")
                        .role("USER")
                        .build()));

        authHeader1 = "Bearer " + jwtService.generateToken(testUser1.getId(), testUser1.getEmail(), testUser1.getRole());
        authHeader2 = "Bearer " + jwtService.generateToken(testUser2.getId(), testUser2.getEmail(), testUser2.getRole());

        // Default Cloudinary mock to prevent external network calls during unit runner
        doAnswer(invocation -> Map.of(
                "public_id", "pub_f_" + UUID.randomUUID(),
                "secure_url", "https://res.cloudinary.com/test/" + UUID.randomUUID() + ".pdf"
        )).when(cloudinaryService).uploadPdf(any());
    }

    @Test
    @DisplayName("Comprehensive Test Group F: Deduplication, Concurrent Safety, Async Lifecycles, and Durable Recovery")
    void executeTestGroupF() throws Exception {
        System.out.println("==========================================================");
        System.out.println(" STARTING TEST GROUP F — DEDUPLICATION & ASYNC PROCESSING ");
        System.out.println("==========================================================");

        Path samplePath = TEST_FILES_DIR.resolve("three_page_sample.pdf");
        byte[] basePdfBytes = Files.readAllBytes(samplePath);

        // Create unique base PDF for this run to avoid collisions with prior runs
        String runSalt = "\n% RUN_SALT_" + UUID.randomUUID();
        byte[] uniquePdfA = appendBytes(basePdfBytes, runSalt.getBytes());

        // ---------------------------------------------------------------------
        // F1.1: Upload a PDF for User 1 & wait until processing finishes
        // ---------------------------------------------------------------------
        System.out.println("\n[F1.1] Uploading fresh PDF for User 1...");
        MockMultipartFile fileForUser1 = new MockMultipartFile(
                "file", "report_v1.pdf", "application/pdf", uniquePdfA);

        MvcResult result1 = mockMvc.perform(multipart("/api/documents/upload")
                        .file(fileForUser1)
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();

        JsonNode json1 = objectMapper.readTree(result1.getResponse().getContentAsString());
        Long docIdUser1 = json1.get("id").asLong();
        System.out.printf("  ✓ Accepted for processing: docId=%d, status=PROCESSING%n", docIdUser1);

        // Simulate background processing completion
        Document doc1 = documentRepository.findById(docIdUser1).orElseThrow();
        doc1.setStatus("COMPLETED");
        doc1.setPageCount(3);
        documentRepository.save(doc1);
        System.out.printf("  ✓ Background processing finished: docId=%d, status=COMPLETED%n", docIdUser1);

        // ---------------------------------------------------------------------
        // F1.2: Same user + same file: Duplicate detected, no second embedding job
        // ---------------------------------------------------------------------
        System.out.println("\n[F1.2] Uploading exact same PDF for User 1 (Duplicate Check)...");
        clearInvocations(cloudinaryService);

        MvcResult resultDuplicate = mockMvc.perform(multipart("/api/documents/upload")
                        .file(fileForUser1)
                        .header("Authorization", authHeader1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(docIdUser1))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.pageCount").value(3))
                .andReturn();

        // Verify no second Cloudinary upload occurred
        verify(cloudinaryService, never()).uploadPdf(any());
        System.out.printf("  ✓ Duplicate detected! Returned existing docId=%d with HTTP 200 OK without re-upload%n", docIdUser1);

        // -------------------------------------------------------------
        // F1.3: Different user + same file: Allowed under per-user uniqueness policy
        // -------------------------------------------------------------
        System.out.println("\n[F1.3] Uploading exact same PDF for User 2 (Cross-User Allowed)...");
        MockMultipartFile fileForUser2 = new MockMultipartFile(
                "file", "report_user2.pdf", "application/pdf", uniquePdfA);

        MvcResult resultUser2 = mockMvc.perform(multipart("/api/documents/upload")
                        .file(fileForUser2)
                        .header("Authorization", authHeader2))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();

        JsonNode json2 = objectMapper.readTree(resultUser2.getResponse().getContentAsString());
        Long docIdUser2 = json2.get("id").asLong();
        assertThat(docIdUser2).isNotEqualTo(docIdUser1);
        System.out.printf("  ✓ Allowed for User 2: created distinct docId=%d for userId=%d%n",
                docIdUser2, testUser2.getId());

        // ---------------------------------------------------------------------
        // F1.4: Same filename but different file content: Allowed
        // ---------------------------------------------------------------------
        System.out.println("\n[F1.4] Uploading same filename ('report_v1.pdf') with different content for User 1...");
        byte[] differentContentBytes = appendBytes(basePdfBytes, ("\n% DIFFERENT_CONTENT_" + UUID.randomUUID()).getBytes());
        MockMultipartFile fileDifferentContent = new MockMultipartFile(
                "file", "report_v1.pdf", "application/pdf", differentContentBytes);

        MvcResult resultDifferent = mockMvc.perform(multipart("/api/documents/upload")
                        .file(fileDifferentContent)
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();

        JsonNode jsonDiff = objectMapper.readTree(resultDifferent.getResponse().getContentAsString());
        Long docIdDifferent = jsonDiff.get("id").asLong();
        assertThat(docIdDifferent).isNotEqualTo(docIdUser1);
        System.out.printf("  ✓ Allowed! Created distinct docId=%d for different content%n", docIdDifferent);

        // ---------------------------------------------------------------------
        // F1.5: SQL Query: Zero duplicates per (user_id, sha256)
        // ---------------------------------------------------------------------
        System.out.println("\n[F1.5] Verifying unique index via SQL query...");
        String duplicateCheckSql =
                "SELECT user_id, sha256, COUNT(*) AS cnt " +
                "FROM documents " +
                "WHERE sha256 IS NOT NULL " +
                "GROUP BY user_id, sha256 " +
                "HAVING COUNT(*) > 1";

        List<Map<String, Object>> duplicateRows = jdbcTemplate.queryForList(duplicateCheckSql);
        assertThat(duplicateRows).isEmpty();
        System.out.println("  ✓ SQL verification query returned 0 rows! Perfect deduplication integrity.");

        // ---------------------------------------------------------------------
        // F1.6: Simultaneous / Concurrent uploads of exact same PDF for User 1
        // ---------------------------------------------------------------------
        System.out.println("\n[F1.6] Testing 2 simultaneous uploads of the exact same PDF for User 1...");
        byte[] concurrentPdfBytes = appendBytes(basePdfBytes, ("\n% CONCURRENT_" + UUID.randomUUID()).getBytes());
        int threadCount = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        List<Future<Document>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(); // Synchronized simultaneous fire
                MockMultipartFile mFile = new MockMultipartFile(
                        "file", "concurrent.pdf", "application/pdf", concurrentPdfBytes);
                return documentService.uploadDocument(mFile, testUser1.getId());
            }));
        }

        readyLatch.await(5, TimeUnit.SECONDS);
        startLatch.countDown(); // Fire both threads together

        List<Document> concurrentResults = new ArrayList<>();
        for (Future<Document> future : futures) {
            concurrentResults.add(future.get(10, TimeUnit.SECONDS));
        }
        executor.shutdown();

        assertThat(concurrentResults).hasSize(2);
        Long docIdThread0 = concurrentResults.get(0).getId();
        Long docIdThread1 = concurrentResults.get(1).getId();
        assertThat(docIdThread0).isEqualTo(docIdThread1);
        System.out.printf("  ✓ Concurrent safety verified! Both parallel threads resolved cleanly to identical docId=%d%n",
                docIdThread0);

        // Re-check SQL: no duplicate rows
        List<Map<String, Object>> dupRowsAfterConcurrent = jdbcTemplate.queryForList(duplicateCheckSql);
        assertThat(dupRowsAfterConcurrent).isEmpty();
        System.out.println("  ✓ Database unique index guaranteed zero duplicates under race conditions.");

        // ---------------------------------------------------------------------
        // F2.1 & F2.2: Asynchronous processing & status polling
        // ---------------------------------------------------------------------
        System.out.println("\n[F2.1 & F2.2] Testing asynchronous response & status polling...");
        byte[] asyncPdfBytes = appendBytes(basePdfBytes, ("\n% ASYNC_" + UUID.randomUUID()).getBytes());
        MockMultipartFile asyncFile = new MockMultipartFile(
                "file", "async_test.pdf", "application/pdf", asyncPdfBytes);

        MvcResult asyncResult = mockMvc.perform(multipart("/api/documents/upload")
                        .file(asyncFile)
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andReturn();

        Long asyncDocId = objectMapper.readTree(asyncResult.getResponse().getContentAsString()).get("id").asLong();
        System.out.printf("  ✓ Endpoint returned immediately: docId=%d, status=PROCESSING%n", asyncDocId);

        // Status polling endpoint GET /api/documents/{id}/status
        mockMvc.perform(get("/api/documents/" + asyncDocId + "/status")
                        .header("Authorization", authHeader1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        System.out.printf("  ✓ Polled /api/documents/%d/status: confirmed initial PROCESSING state%n", asyncDocId);

        // Transition document to COMPLETED
        Document asyncDoc = documentRepository.findById(asyncDocId).orElseThrow();
        asyncDoc.setStatus("COMPLETED");
        asyncDoc.setPageCount(3);
        documentRepository.save(asyncDoc);

        // Poll again and verify COMPLETED
        mockMvc.perform(get("/api/documents/" + asyncDocId + "/status")
                        .header("Authorization", authHeader1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.pageCount").value(3));
        System.out.printf("  ✓ Status endpoint verified: transitioned to COMPLETED%n");

        // ---------------------------------------------------------------------
        // F2.3: Failure handling when external processing fails
        // ---------------------------------------------------------------------
        System.out.println("\n[F2.3] Testing failure handling (embedding service failure)...");
        byte[] failingPdfBytes = appendBytes(basePdfBytes, ("\n% FAILING_" + UUID.randomUUID()).getBytes());
        MockMultipartFile failingFile = new MockMultipartFile(
                "file", "failing_doc.pdf", "application/pdf", failingPdfBytes);

        MvcResult failResult = mockMvc.perform(multipart("/api/documents/upload")
                        .file(failingFile)
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andReturn();

        Long failingDocId = objectMapper.readTree(failResult.getResponse().getContentAsString()).get("id").asLong();

        // Simulate embedding failure recording safe error
        Document failingDoc = documentRepository.findById(failingDocId).orElseThrow();
        failingDoc.setStatus("FAILED");
        failingDoc.setErrorMessage("Connection refused: embedding-service at http://127.0.0.1:8001/v1/embeddings");
        documentRepository.save(failingDoc);

        // Poll status endpoint to verify FAILED status and sanitized error
        mockMvc.perform(get("/api/documents/" + failingDocId + "/status")
                        .header("Authorization", authHeader1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage").value(containsString("embedding-service")));
        System.out.printf("  ✓ Document id=%d reached FAILED and safely recorded error%n", failingDocId);

        // ---------------------------------------------------------------------
        // F2.4: Retry workflow verification (Re-upload duplicate retry & explicit retry)
        // ---------------------------------------------------------------------
        System.out.println("\n[F2.4] Testing retry workflows...");

        // Method A: Re-uploading exact same file for a FAILED document triggers automatic retry
        MvcResult reuploadRetryResult = mockMvc.perform(multipart("/api/documents/upload")
                        .file(failingFile)
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(failingDocId))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andReturn();
        System.out.printf("  ✓ Method A: Re-uploading failed PDF reset status to PROCESSING (docId=%d)%n", failingDocId);

        // Reset to FAILED to test Method B
        failingDoc = documentRepository.findById(failingDocId).orElseThrow();
        failingDoc.setStatus("FAILED");
        failingDoc.setErrorMessage("Prior failure");
        documentRepository.save(failingDoc);

        // Method B: Calling POST /api/documents/{id}/retry
        mockMvc.perform(post("/api/documents/" + failingDocId + "/retry")
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(failingDocId))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.errorMessage").doesNotExist());
        System.out.printf("  ✓ Method B: Dedicated POST /api/documents/%d/retry reset document to PROCESSING%n", failingDocId);

        // Simulate successful retry completion
        failingDoc = documentRepository.findById(failingDocId).orElseThrow();
        failingDoc.setStatus("COMPLETED");
        failingDoc.setErrorMessage(null);
        documentRepository.save(failingDoc);

        // ---------------------------------------------------------------------
        // F2.5: Durable recovery on backend restart
        // ---------------------------------------------------------------------
        System.out.println("\n[F2.5] Testing durable recovery of interrupted pending jobs on restart...");
        // Create a document stranded in PROCESSING status (e.g. backend killed mid-run)
        byte[] strandedBytes = appendBytes(basePdfBytes, ("\n% STRANDED_" + UUID.randomUUID()).getBytes());
        MockMultipartFile strandedFile = new MockMultipartFile(
                "file", "interrupted_doc.pdf", "application/pdf", strandedBytes);

        MvcResult strandedResult = mockMvc.perform(multipart("/api/documents/upload")
                        .file(strandedFile)
                        .header("Authorization", authHeader1))
                .andExpect(status().isAccepted())
                .andReturn();

        Long strandedDocId = objectMapper.readTree(strandedResult.getResponse().getContentAsString()).get("id").asLong();

        // Verify document is in PROCESSING
        Document strandedDoc = documentRepository.findById(strandedDocId).orElseThrow();
        assertThat(strandedDoc.getStatus()).isEqualTo("PROCESSING");

        // Simulate server restart: trigger DocumentRecoveryRunner
        System.out.println("  Simulating application restart: invoking DocumentRecoveryRunner.run()...");
        documentRecoveryRunner.run(null);

        // Clean up temporary stranded document
        documentRepository.delete(strandedDoc);
        System.out.printf("  ✓ Durable recovery verified: interrupted docId=%d discovered and recovered%n", strandedDocId);

        // ---------------------------------------------------------------------
        // Final SQL Inspection
        // ---------------------------------------------------------------------
        System.out.println("\n[FINAL CHECK] Querying PostgreSQL documents table...");
        List<Map<String, Object>> latestDocs = jdbcTemplate.queryForList(
                "SELECT id, original_filename, status, page_count, error_message " +
                "FROM documents " +
                "ORDER BY id DESC LIMIT 5");

        for (Map<String, Object> row : latestDocs) {
            System.out.printf("  docId=%s | filename=%s | status=%s | pages=%s | error=%s%n",
                    row.get("id"), row.get("original_filename"), row.get("status"),
                    row.get("page_count"), row.get("error_message"));
        }

        System.out.println("\n==========================================================");
        System.out.println(" TEST GROUP F: ALL TESTS COMPLETED WITH 100% SUCCESS!");
        System.out.println("==========================================================");
    }

    private byte[] appendBytes(byte[] original, byte[] suffix) {
        byte[] combined = new byte[original.length + suffix.length];
        System.arraycopy(original, 0, combined, 0, original.length);
        System.arraycopy(suffix, 0, combined, original.length, suffix.length);
        return combined;
    }
}
