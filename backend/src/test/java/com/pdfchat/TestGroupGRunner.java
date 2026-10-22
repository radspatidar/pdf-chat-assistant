package com.pdfchat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import com.pdfchat.service.CloudinaryService;
import com.pdfchat.service.DocumentProcessingService;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class TestGroupGRunner {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private DocumentProcessingService documentProcessingService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @SpyBean
    private CloudinaryService cloudinaryService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final Path TEST_FILES_DIR = Paths.get("..", "test-files");

    @Autowired
    private com.pdfchat.security.JwtService jwtService;

    private User testUser;
    private String authHeader;

    @BeforeEach
    void setUp() throws Exception {
        testUser = userRepository.findByEmail("test@pdfchat.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .name("Test User")
                        .email("test@pdfchat.com")
                        .passwordHash("test_hash")
                        .role("USER")
                        .build()));

        authHeader = "Bearer " + jwtService.generateToken(testUser.getId(), testUser.getEmail(), testUser.getRole());

        Path samplePath = TEST_FILES_DIR.resolve("three_page_sample.pdf").toAbsolutePath().normalize();
        Path scannedPath = TEST_FILES_DIR.resolve("scanned.pdf").toAbsolutePath().normalize();

        // Return local file URLs so documentProcessingService can read the byte stream
        doAnswer(invocation -> {
            org.springframework.web.multipart.MultipartFile mf = invocation.getArgument(0);
            String url = mf.getOriginalFilename() != null && mf.getOriginalFilename().contains("scanned")
                    ? scannedPath.toUri().toURL().toString()
                    : samplePath.toUri().toURL().toString();
            return Map.of(
                    "public_id", "pub_g_" + UUID.randomUUID(),
                    "secure_url", url
            );
        }).when(cloudinaryService).uploadPdf(any());
    }

    @Test
    @DisplayName("Test Group G: Verify Stored Embeddings, Vector Dimensions, Completeness & Empty-Text Policy")
    void executeTestGroupG() throws Exception {
        System.out.println("==========================================================");
        System.out.println(" STARTING TEST GROUP G — VERIFY STORED EMBEDDINGS ");
        System.out.println("==========================================================");

        // ---------------------------------------------------------------------
        // G1: Ingest and process a fresh valid 3-page PDF
        // ---------------------------------------------------------------------
        System.out.println("\n[G1] Ingesting fresh PDF for embedding verification...");
        Path samplePath = TEST_FILES_DIR.resolve("three_page_sample.pdf");
        byte[] basePdfBytes = Files.readAllBytes(samplePath);
        byte[] uniqueBytes = appendBytes(basePdfBytes, ("\n% GROUP_G_" + UUID.randomUUID()).getBytes());

        MockMultipartFile file = new MockMultipartFile(
                "file", "group_g_sample.pdf", "application/pdf", uniqueBytes);

        MvcResult uploadResult = mockMvc.perform(multipart("/api/documents/upload")
                        .file(file)
                        .header("Authorization", authHeader))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andReturn();

        Long docId = objectMapper.readTree(uploadResult.getResponse().getContentAsString()).get("id").asLong();
        System.out.printf("  ✓ Upload accepted: docId=%d%n", docId);

        // Process document chunks and vectors
        System.out.println("  Executing document chunking and vector embedding...");
        documentProcessingService.processDocument(docId);

        Document completedDoc = documentRepository.findById(docId).orElseThrow();
        assertThat(completedDoc.getStatus()).isEqualTo("COMPLETED");
        System.out.printf("  ✓ Document id=%d reached status COMPLETED with %d pages%n",
                docId, completedDoc.getPageCount());

        // ---------------------------------------------------------------------
        // G2: Query stored chunks and verify model, declared dims, actual dims & non-null
        // ---------------------------------------------------------------------
        System.out.println("\n[G2] Executing Test Group G SQL verification on document_chunks...");
        String chunkSql = """
                SELECT
                    c.id,
                    c.document_id,
                    c.chunk_index,
                    c.page_number,
                    c.embedding_model,
                    c.embedding_dimensions,
                    vector_dims(c.embedding) AS actual_dimensions,
                    c.embedding IS NOT NULL AS has_embedding
                FROM document_chunks c
                WHERE c.document_id = ?
                ORDER BY c.chunk_index
                """;

        List<Map<String, Object>> chunks = jdbcTemplate.queryForList(chunkSql, docId);
        assertThat(chunks).isNotEmpty();
        System.out.printf("  Found %d chunks for document id=%d:%n", chunks.size(), docId);

        for (Map<String, Object> chunk : chunks) {
            String model = (String) chunk.get("embedding_model");
            Integer declaredDims = (Integer) chunk.get("embedding_dimensions");
            Integer actualDims = (Integer) chunk.get("actual_dimensions");
            Boolean hasEmbedding = (Boolean) chunk.get("has_embedding");

            System.out.printf("    chunk_index=%s | model=%s | declared_dims=%s | actual_dims=%s | has_embedding=%s%n",
                    chunk.get("chunk_index"), model, declaredDims, actualDims, hasEmbedding);

            assertThat(model).isEqualTo("intfloat/multilingual-e5-small");
            assertThat(declaredDims).isEqualTo(384);
            assertThat(actualDims).isEqualTo(384);
            assertThat(hasEmbedding).isTrue();
        }
        System.out.println("  ✓ All chunks matched 100%: model=intfloat/multilingual-e5-small, dims=384, has_embedding=true");

        // ---------------------------------------------------------------------
        // G3: Check incomplete processing across all documents
        // ---------------------------------------------------------------------
        System.out.println("\n[G3] Checking incomplete processing across documents table...");
        String incompleteCheckSql = """
                SELECT
                    d.id,
                    d.status,
                    COUNT(c.id) AS chunk_count,
                    COUNT(c.embedding) AS embedded_chunk_count
                FROM documents d
                LEFT JOIN document_chunks c ON c.document_id = d.id
                GROUP BY d.id, d.status
                ORDER BY d.id
                """;

        List<Map<String, Object>> docStats = jdbcTemplate.queryForList(incompleteCheckSql);
        for (Map<String, Object> stat : docStats) {
            String docStatus = (String) stat.get("status");
            Number chunkCount = (Number) stat.get("chunk_count");
            Number embeddedCount = (Number) stat.get("embedded_chunk_count");

            if ("COMPLETED".equals(docStatus)) {
                // For every COMPLETED document, embedded chunks must equal chunk count
                assertThat(embeddedCount.longValue())
                        .as("Document id=" + stat.get("id") + " has mismatched embedding count")
                        .isEqualTo(chunkCount.longValue());
            } else if ("FAILED".equals(docStatus)) {
                assertThat(chunkCount.longValue()).isEqualTo(0L);
            }
        }
        System.out.println("  ✓ For every document marked COMPLETED, embedded_chunk_count equals chunk_count!");

        // ---------------------------------------------------------------------
        // G4: Scanned / Empty-Text Document Policy Verification
        // ---------------------------------------------------------------------
        System.out.println("\n[G4] Testing explicit empty-text policy on scanned PDF...");
        Path scannedPath = TEST_FILES_DIR.resolve("scanned.pdf");
        byte[] scannedBytes = Files.readAllBytes(scannedPath);

        MockMultipartFile scannedFile = new MockMultipartFile(
                "file", "scanned_empty_text.pdf", "application/pdf", scannedBytes);

        MvcResult scannedResult = mockMvc.perform(multipart("/api/documents/upload")
                        .file(scannedFile)
                        .header("Authorization", authHeader))
                .andExpect(status().isAccepted())
                .andReturn();

        Long scannedDocId = objectMapper.readTree(scannedResult.getResponse().getContentAsString()).get("id").asLong();

        // Process scanned document
        documentProcessingService.processDocument(scannedDocId);

        Document scannedDoc = documentRepository.findById(scannedDocId).orElseThrow();
        assertThat(scannedDoc.getStatus()).isEqualTo("FAILED");
        assertThat(scannedDoc.getErrorMessage()).contains("PDF contains no extractable text");

        // Verify zero chunks created for the failed empty-text document
        int scannedChunks = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = ?", Integer.class, scannedDocId);
        assertThat(scannedChunks).isEqualTo(0);
        System.out.printf("  ✓ Scanned document id=%d correctly marked FAILED with zero chunks (Empty-Text Policy preserved)%n", scannedDocId);

        System.out.println("\n==========================================================");
        System.out.println(" TEST GROUP G: ALL EMBEDDING & CONSISTENCY TESTS PASSED! ");
        System.out.println("==========================================================");
    }

    private byte[] appendBytes(byte[] original, byte[] suffix) {
        byte[] combined = new byte[original.length + suffix.length];
        System.arraycopy(original, 0, combined, 0, original.length);
        System.arraycopy(suffix, 0, combined, original.length, suffix.length);
        return combined;
    }
}
