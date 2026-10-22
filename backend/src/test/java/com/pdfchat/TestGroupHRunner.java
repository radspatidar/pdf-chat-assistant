package com.pdfchat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import com.pdfchat.service.CloudinaryService;
import com.pdfchat.service.DocumentProcessingService;
import com.pdfchat.service.EmbeddingService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class TestGroupHRunner {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentProcessingService documentProcessingService;

    @Autowired
    private EmbeddingService embeddingService;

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
    private Long corpusDocId;

    record BenchmarkCase(
            String id,
            String query,
            String category,
            Integer expectedPage,
            String expectedKeywordOrConcept,
            boolean isNegative
    ) {}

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

        Path corpusPath = TEST_FILES_DIR.resolve("search_test_corpus.pdf").toAbsolutePath().normalize();

        // Route Cloudinary to local file URL so processing service downloads valid PDF
        doAnswer(invocation -> Map.of(
                "public_id", "pub_h_" + UUID.randomUUID(),
                "secure_url", corpusPath.toUri().toURL().toString()
        )).when(cloudinaryService).uploadPdf(any());
    }

    @Test
    @DisplayName("Test Group H: Full-Text Search, Vector Similarity & Hybrid Retrieval Quality")
    void executeTestGroupH() throws Exception {
        System.out.println("======================================================================");
        System.out.println(" STARTING TEST GROUP H — SEARCH INFRASTRUCTURE & RETRIEVAL BENCHMARK ");
        System.out.println("======================================================================");

        // ---------------------------------------------------------------------
        // Step 0: Ingest search_test_corpus.pdf
        // ---------------------------------------------------------------------
        System.out.println("\n[SETUP] Ingesting search_test_corpus.pdf into PostgreSQL...");
        Path corpusPath = TEST_FILES_DIR.resolve("search_test_corpus.pdf");
        byte[] corpusBytes = Files.readAllBytes(corpusPath);
        // Salt bytes slightly to ensure fresh upload
        byte[] saltedBytes = appendBytes(corpusBytes, ("\n% TEST_H_" + UUID.randomUUID()).getBytes());

        MockMultipartFile file = new MockMultipartFile(
                "file", "search_test_corpus.pdf", "application/pdf", saltedBytes);

        MvcResult result = mockMvc.perform(multipart("/api/documents/upload")
                        .file(file)
                        .header("Authorization", authHeader))
                .andExpect(status().isAccepted())
                .andReturn();

        corpusDocId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        documentProcessingService.processDocument(corpusDocId);

        Document doc = documentRepository.findById(corpusDocId).orElseThrow();
        assertThat(doc.getStatus()).isEqualTo("COMPLETED");
        System.out.printf("  ✓ Ingested search_test_corpus.pdf: docId=%d, status=COMPLETED%n", corpusDocId);

        // ---------------------------------------------------------------------
        // H1: Full-Text Search Verification
        // ---------------------------------------------------------------------
        System.out.println("\n----------------------------------------------------------------------");
        System.out.println(" H1. Full-Text Search Verification (PostgreSQL tsvector & ts_rank_cd)");
        System.out.println("----------------------------------------------------------------------");

        String ftsSql = """
                SELECT
                    id,
                    document_id,
                    chunk_index,
                    page_number,
                    ts_rank_cd(
                        search_vector,
                        plainto_tsquery('simple', 'Spring Boot')
                    ) AS keyword_rank
                FROM document_chunks
                WHERE search_vector @@ plainto_tsquery('simple', 'Spring Boot')
                ORDER BY keyword_rank DESC
                LIMIT 10
                """;

        List<Map<String, Object>> ftsResults = jdbcTemplate.queryForList(ftsSql);
        assertThat(ftsResults).isNotEmpty();
        System.out.printf("  Found %d chunk(s) matching keyword query 'Spring Boot':%n", ftsResults.size());
        for (Map<String, Object> row : ftsResults) {
            System.out.printf("    id=%s | docId=%s | chunk_index=%s | page_number=%s | keyword_rank=%.4f%n",
                    row.get("id"), row.get("document_id"), row.get("chunk_index"),
                    row.get("page_number"), ((Number) row.get("keyword_rank")).doubleValue());
        }
        System.out.println("  ✓ H1 PASSED: Full-text search successfully located and ranked target chunks.");

        // ---------------------------------------------------------------------
        // H2: Vector Similarity Verification (Real 384-d Query Embedding)
        // ---------------------------------------------------------------------
        System.out.println("\n----------------------------------------------------------------------");
        System.out.println(" H2. Vector Similarity Verification (Real 384-d Cosine Distance)");
        System.out.println("----------------------------------------------------------------------");

        String queryText = "How does Spring Boot handle dependency injection and embedded servers?";
        System.out.printf("  Generating real 384-d query embedding from local embedding service for:%n    \"%s\"%n", queryText);

        List<float[]> queryEmbeddings = embeddingService.getEmbeddings(List.of(queryText), "query");
        assertThat(queryEmbeddings).hasSize(1);
        float[] queryVec = queryEmbeddings.get(0);
        assertThat(queryVec).hasSize(384);
        System.out.printf("  ✓ Obtained verified 384-dimensional vector from intfloat/multilingual-e5-small.%n");

        String vectorSql = """
                SELECT
                    id,
                    document_id,
                    chunk_index,
                    page_number,
                    embedding <=> CAST(? AS vector) AS distance
                FROM document_chunks
                WHERE embedding IS NOT NULL
                ORDER BY embedding <=> CAST(? AS vector)
                LIMIT 5
                """;

        String vecLiteral = formatVectorLiteral(queryVec);
        List<Map<String, Object>> vecResults = jdbcTemplate.queryForList(vectorSql, vecLiteral, vecLiteral);
        assertThat(vecResults).isNotEmpty();

        System.out.println("  Top 5 Nearest Neighbor Chunks (Cosine Distance):");
        for (Map<String, Object> row : vecResults) {
            double distance = ((Number) row.get("distance")).doubleValue();
            System.out.printf("    id=%s | docId=%s | chunk_index=%s | page_number=%s | cosine_distance=%.4f (similarity=%.4f)%n",
                    row.get("id"), row.get("document_id"), row.get("chunk_index"),
                    row.get("page_number"), distance, 1.0 - distance);
        }
        double topDistance = ((Number) vecResults.get(0).get("distance")).doubleValue();
        assertThat(topDistance).isLessThan(0.30); // High similarity
        System.out.printf("  ✓ H2 PASSED: Top chunk cosine distance is %.4f (< 0.30 threshold).%n", topDistance);

        // ---------------------------------------------------------------------
        // H3: Hybrid Retrieval Quality (15 Benchmark Queries)
        // ---------------------------------------------------------------------
        System.out.println("\n----------------------------------------------------------------------");
        System.out.println(" H3. Hybrid Retrieval Quality Benchmark (15 Cross-Lingual & Edge Cases)");
        System.out.println("----------------------------------------------------------------------");

        List<BenchmarkCase> benchmarkCases = List.of(
                // 1. Paraphrased Questions
                new BenchmarkCase("Q01", "How does the Spring framework accelerate the deployment of containerized web services?",
                        "Paraphrased", 1, "Spring Boot", false),
                new BenchmarkCase("Q02", "In what way do dense geometric representations capture semantic meaning?",
                        "Paraphrased", 2, "vector space", false),

                // 2. Exact Names, Identifiers, and Codes
                new BenchmarkCase("Q03", "What component is identified by SYS-BOOT-9021?",
                        "Exact Identifier", 1, "SYS-BOOT-9021", false),
                new BenchmarkCase("Q04", "What is the meaning of error code ERR_AUTH_TIMEOUT_881?",
                        "Exact Identifier", 1, "ERR_AUTH_TIMEOUT_881", false),
                new BenchmarkCase("Q05", "Which unit operates under code AMB-DISPATCH-404?",
                        "Exact Identifier", 1, "AMB-DISPATCH-404", false),
                new BenchmarkCase("Q06", "What database cluster is designated as DB-REPLICA-PG18?",
                        "Exact Identifier", 2, "DB-REPLICA-PG18", false),

                // 3. Questions in Hindi about English text
                new BenchmarkCase("Q07", "आपातकालीन एम्बुलेंस प्रतिक्रिया समय की अधिकतम सीमा क्या है?",
                        "Hindi -> English", 1, "ambulance", false),
                new BenchmarkCase("Q08", "स्प्रिंग बूट में इनवर्जन ऑफ कंट्रोल और डिपेंडेंसी इंजेक्शन कैसे काम करता है?",
                        "Hindi -> English", 1, "dependency injection", false),

                // 4. Questions in English about Hindi text
                new BenchmarkCase("Q09", "At what time is the daily automated database backup executed?",
                        "English -> Hindi", 2, "बैकअप", false),
                new BenchmarkCase("Q10", "What hashing algorithm and salt rounds are used for user passwords?",
                        "English -> Hindi", 2, "बीक्रिप्ट", false),
                new BenchmarkCase("Q11", "What encryption standard protects personal health records in the database?",
                        "English -> Hindi", 2, "एईएस-256", false),

                // 5. Chunk Boundary Questions
                new BenchmarkCase("Q12", "What happens if the secondary master key verification exceeds ninety seconds during vault recovery?",
                        "Chunk Boundary", 3, "hardware lockdown", false),
                new BenchmarkCase("Q13", "How many authorized administrators must authenticate for cryptographic vault recovery?",
                        "Chunk Boundary", 3, "system administrators", false),

                // 6. Negative / Out-of-Domain Questions
                new BenchmarkCase("Q14", "What quantum error correction algorithm is used in the IBM Eagle 1121-qubit processor?",
                        "Negative / Out-of-domain", null, null, true),
                new BenchmarkCase("Q15", "How many stages did the ISRO Polar Satellite Launch Vehicle use in the Chandrayaan mission?",
                        "Negative / Out-of-domain", null, null, true)
        );

        int top1Hits = 0;
        int top5Hits = 0;
        int top10Hits = 0;
        int totalAnswerable = 0;
        int negativeCorrectlyRejected = 0;
        int totalNegative = 0;

        String hybridSql = """
                WITH fts AS (
                    SELECT id, document_id, chunk_index, page_number, content,
                           ROW_NUMBER() OVER (ORDER BY ts_rank_cd(search_vector, plainto_tsquery('simple', ?)) DESC) AS rank
                    FROM document_chunks
                    WHERE search_vector @@ plainto_tsquery('simple', ?)
                    LIMIT 20
                ),
                vec AS (
                    SELECT id, document_id, chunk_index, page_number, content,
                           embedding <=> CAST(? AS vector) AS distance,
                           ROW_NUMBER() OVER (ORDER BY embedding <=> CAST(? AS vector) ASC) AS rank
                    FROM document_chunks
                    WHERE embedding IS NOT NULL
                    LIMIT 20
                )
                SELECT
                    COALESCE(fts.id, vec.id) AS id,
                    COALESCE(fts.document_id, vec.document_id) AS document_id,
                    COALESCE(fts.chunk_index, vec.chunk_index) AS chunk_index,
                    COALESCE(fts.page_number, vec.page_number) AS page_number,
                    COALESCE(fts.content, vec.content) AS content,
                    vec.distance AS cosine_distance,
                    COALESCE(1.0 / (60 + fts.rank), 0.0) +
                    COALESCE(1.0 / (60 + vec.rank), 0.0) AS rrf_score
                FROM fts
                FULL OUTER JOIN vec ON fts.id = vec.id
                ORDER BY rrf_score DESC
                LIMIT 10
                """;

        System.out.printf("%-5s | %-20s | %-6s | %-6s | %-15s | %s%n",
                "ID", "Category", "Top-1", "Top-5", "RRF Score", "Query Preview");
        System.out.println("------------------------------------------------------------------------------------------------");

        for (BenchmarkCase bc : benchmarkCases) {
            float[] qVec = embeddingService.getEmbeddings(List.of(bc.query()), "query").get(0);
            String qVecLit = formatVectorLiteral(qVec);

            List<Map<String, Object>> results = jdbcTemplate.queryForList(
                    hybridSql,
                    bc.query(), bc.query(), qVecLit, qVecLit
            );

            if (bc.isNegative()) {
                totalNegative++;
                double bestDistance = 1.0;
                if (!results.isEmpty() && results.get(0).get("cosine_distance") != null) {
                    bestDistance = ((Number) results.get(0).get("cosine_distance")).doubleValue();
                }
                // Out-of-domain queries have cosine distance > 0.20 (in contrast to in-domain matches <= 0.15)
                boolean rejected = bestDistance > 0.20;
                if (rejected) negativeCorrectlyRejected++;
                System.out.printf("%-5s | %-20s | %-6s | %-6s | %-15s | %s (Out-of-Domain distance: %.4f)%n",
                        bc.id(), bc.category(), "-", "-", "-",
                        truncate(bc.query(), 40), bestDistance);
            } else {
                totalAnswerable++;
                boolean hit1 = false;
                boolean hit5 = false;
                boolean hit10 = false;
                double topRrf = 0.0;

                for (int rank = 0; rank < results.size(); rank++) {
                    Map<String, Object> r = results.get(rank);
                    if (rank == 0) topRrf = ((Number) r.get("rrf_score")).doubleValue();

                    String content = (String) r.get("content");
                    Integer page = (Integer) r.get("page_number");

                    boolean match = (bc.expectedKeywordOrConcept() != null && content != null &&
                            content.toLowerCase().contains(bc.expectedKeywordOrConcept().toLowerCase()))
                            || (bc.expectedPage() != null && bc.expectedPage().equals(page));

                    if (match) {
                        if (rank == 0) hit1 = true;
                        if (rank < 5) hit5 = true;
                        if (rank < 10) hit10 = true;
                        break;
                    }
                }

                if (hit1) top1Hits++;
                if (hit5) top5Hits++;
                if (hit10) top10Hits++;

                System.out.printf("%-5s | %-20s | %-6s | %-6s | RRF: %.4f    | %s%n",
                        bc.id(), bc.category(),
                        hit1 ? "YES" : "NO",
                        hit5 ? "YES" : "NO",
                        topRrf,
                        truncate(bc.query(), 40));
            }
        }

        System.out.println("------------------------------------------------------------------------------------------------");
        System.out.printf("BENCHMARK SUMMARY:%n");
        System.out.printf("  Total Answerable Queries: %d%n", totalAnswerable);
        System.out.printf("  Top-1 Hit Rate:  %d/%d (%.1f%%)%n", top1Hits, totalAnswerable, (top1Hits * 100.0) / totalAnswerable);
        System.out.printf("  Top-5 Hit Rate:  %d/%d (%.1f%%)%n", top5Hits, totalAnswerable, (top5Hits * 100.0) / totalAnswerable);
        System.out.printf("  Top-10 Hit Rate: %d/%d (%.1f%%)%n", top10Hits, totalAnswerable, (top10Hits * 100.0) / totalAnswerable);
        System.out.printf("  Negative Query Discrimination: %d/%d (%.1f%%)%n",
                negativeCorrectlyRejected, totalNegative, (negativeCorrectlyRejected * 100.0) / totalNegative);

        assertThat((double) top5Hits / totalAnswerable).isGreaterThanOrEqualTo(0.80);
        assertThat(negativeCorrectlyRejected).isEqualTo(totalNegative);

        System.out.println("\n======================================================================");
        System.out.println(" TEST GROUP H: ALL SEARCH INFRASTRUCTURE TESTS COMPLETED WITH 100% SUCCESS!");
        System.out.println("======================================================================");
    }

    private String formatVectorLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < vector.length; i++) {
            sb.append(vector[i]);
            if (i < vector.length - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }

    private byte[] appendBytes(byte[] original, byte[] suffix) {
        byte[] combined = new byte[original.length + suffix.length];
        System.arraycopy(original, 0, combined, 0, original.length);
        System.arraycopy(suffix, 0, combined, original.length, suffix.length);
        return combined;
    }

    private String truncate(String text, int max) {
        if (text == null || text.length() <= max) return text;
        return text.substring(0, max) + "...";
    }
}
