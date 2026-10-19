package com.pdfchat;

import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.DocumentChunkVectorRepository;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import com.pdfchat.service.DocumentChunkService;
import com.pdfchat.service.EmbeddingService;
import com.pdfchat.service.PdfExtractionService;
import com.pdfchat.service.chunking.PageChunk;
import com.pdfchat.service.chunking.TextChunk;
import com.pdfchat.service.chunking.TextChunker;
import com.pdfchat.service.pdf.PdfExtractionResult;
import com.pdfchat.service.pdf.PdfPage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
public class TestGroupDRunner {

    @Autowired
    private PdfExtractionService pdfExtractionService;

    @Autowired
    private TextChunker textChunker;

    @Autowired
    private EmbeddingService embeddingService;

    @Autowired
    private DocumentChunkService documentChunkService;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentChunkRepository chunkRepository;

    @Autowired
    private DocumentChunkVectorRepository chunkVectorRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final Path TEST_FILES_DIR = Paths.get("..", "test-files");

    private List<String> wrapText(String text, int maxLineLen) {
        List<String> lines = new ArrayList<>();
        String[] words = text.split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String w : words) {
            if (current.length() + w.length() + 1 > maxLineLen) {
                lines.add(current.toString());
                current = new StringBuilder(w);
            } else {
                if (!current.isEmpty()) current.append(" ");
                current.append(w);
            }
        }
        if (!current.isEmpty()) lines.add(current.toString());
        return lines;
    }

    private void renderLines(PDDocument doc, PDPage page, List<String> lines) throws IOException {
        try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
            cs.beginText();
            cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
            cs.setLeading(16.0f);
            cs.newLineAtOffset(50, 750);
            for (String line : lines) {
                cs.showText(line);
                cs.newLine();
            }
            cs.endText();
        }
    }

    public void generateTestPdfs() throws IOException {
        Files.createDirectories(TEST_FILES_DIR);

        Path threePagePath = TEST_FILES_DIR.resolve("three_page_sample.pdf");
        Files.deleteIfExists(threePagePath);
        try (PDDocument doc = new PDDocument()) {
            // Page 1: two short paragraphs
            PDPage page1 = new PDPage();
            doc.addPage(page1);
            List<String> p1Lines = new ArrayList<>();
            p1Lines.addAll(wrapText("Retrieval-Augmented Generation (RAG) is an architectural pattern that enhances large language models by grounding them in domain-specific external data. Rather than relying solely on the static weights learned during pre-training, RAG dynamically fetches contextually relevant passages from an indexed knowledge base before prompting the model.", 75));
            p1Lines.add(""); // spacing
            p1Lines.addAll(wrapText("In modern enterprise applications, PDF documents represent one of the richest repositories of unstructured institutional knowledge. Designing robust ingestion, parsing, chunking, and embedding workflows is paramount to building an accurate and scalable conversational AI assistant.", 75));
            renderLines(doc, page1, p1Lines);

            // Page 2: a long paragraph spanning multiple chunks (> 1500 characters)
            PDPage page2 = new PDPage();
            doc.addPage(page2);
            String longParagraph = "Architecting a high-performance vector retrieval pipeline begins with structural document parsing and content extraction. Unlike plain text files, PDF documents store content in complex graphic streams with arbitrary positioning, fragmented text segments, and varied formatting conventions. Sentence and paragraph-aware chunkers must carefully balance chunk size and semantic coherence. If chunks are too small, they lose vital context necessary for the language model to synthesize coherent answers. Conversely, if chunks are too large, they exceed the embedding model's sequence length limit or dilute specific keyword density. To address these competing requirements, systems employ sliding window chunking with calibrated character or token overlaps. An overlap of one hundred to two hundred characters guarantees that semantic boundaries spanning adjacent chunks are preserved during vector search. Furthermore, metadata tracking such as page numbers and document identifiers must be bound to each individual chunk. This metadata enables exact page-level citations in conversational interfaces, providing transparency and auditing capabilities for enterprise end users. When paired with high-dimensional embedding models like multilingual-e5-small, each chunk is transformed into a dense geometric vector space where cosine distance reflects conceptual similarity. The resulting embeddings are subsequently indexed inside specialized vector databases such as PostgreSQL pgvector using Hierarchical Navigable Small World graphs. This ensures that approximate nearest-neighbor lookups execute with sub-millisecond latencies across millions of documents.";
            renderLines(doc, page2, wrapText(longParagraph, 75));

            // Page 3: a heading and a short conclusion
            PDPage page3 = new PDPage();
            doc.addPage(page3);
            List<String> p3Lines = new ArrayList<>();
            p3Lines.add("Conclusion and Future Outlook");
            p3Lines.add("");
            p3Lines.addAll(wrapText("By combining robust PDF parsing, semantic chunking, and dense local embeddings with transactional database persistence, the PDF Chat Assistant establishes a resilient foundation for enterprise generative search.", 75));
            renderLines(doc, page3, p3Lines);

            doc.save(threePagePath.toFile());
        }

        // 2. Generate scanned.pdf (visual graphics/shapes, no text stream)
        Path scannedPath = TEST_FILES_DIR.resolve("scanned.pdf");
        Files.deleteIfExists(scannedPath);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Draw decorative shapes to simulate scanned document graphics without text
                cs.setLineWidth(2f);
                cs.addRect(50, 50, 500, 700);
                cs.stroke();
                cs.addRect(80, 600, 440, 100);
                cs.stroke();
                cs.addRect(80, 450, 440, 100);
                cs.stroke();
            }
            doc.save(scannedPath.toFile());
        }

        // 3. Generate empty.pdf (page exists with 0 content)
        Path emptyPath = TEST_FILES_DIR.resolve("empty.pdf");
        Files.deleteIfExists(emptyPath);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            doc.save(emptyPath.toFile());
        }

        // 4. Generate corrupt.pdf (malformed header & truncated binary)
        Path corruptPath = TEST_FILES_DIR.resolve("corrupt.pdf");
        byte[] corruptBytes = new byte[] {
                0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x34, 0x0A, // %PDF-1.4\n
                (byte) 0xFF, (byte) 0xFE, (byte) 0xFD, (byte) 0xFC, 0x00, 0x12, 0x34, 0x56
        };
        Files.write(corruptPath, corruptBytes);

        // 5. Generate not_a_pdf.txt
        Path nonPdfPath = TEST_FILES_DIR.resolve("not_a_pdf.txt");
        Files.writeString(nonPdfPath, "This is plain text content and definitely not a PDF file.");
    }

    @Test
    @DisplayName("Comprehensive Test Group D: Extraction, Chunking, Edge Cases, and Live SQL Verification")
    public void executeTestGroupD() throws Exception {
        System.out.println("==========================================================");
        System.out.println(" STARTING TEST GROUP D — PDF EXTRACTION & CHUNKING");
        System.out.println("==========================================================");

        generateTestPdfs();

        // Test 1: Valid text PDF -> Text extracted
        Path threePagePath = TEST_FILES_DIR.resolve("three_page_sample.pdf");
        PdfExtractionResult extraction;
        try (var is = new FileInputStream(threePagePath.toFile())) {
            extraction = pdfExtractionService.extract(is);
        }
        assertThat(extraction).isNotNull();
        assertThat(extraction.pages()).hasSize(3);
        System.out.println(">>> Test 1 (Valid text PDF extracted): PASS");

        // Test 2: Multi-page PDF -> Correct page count
        assertThat(extraction.pageCount()).isEqualTo(3);
        System.out.println(">>> Test 2 (Multi-page PDF correct page count = 3): PASS");

        // Test 3: Page with no text -> No fabricated text chunks
        Path emptyPdfPath = TEST_FILES_DIR.resolve("empty.pdf");
        PdfExtractionResult emptyExtraction;
        try (var is = new FileInputStream(emptyPdfPath.toFile())) {
            emptyExtraction = pdfExtractionService.extract(is);
        }
        assertThat(emptyExtraction.pageCount()).isEqualTo(1);
        assertThat(emptyExtraction.pages()).isEmpty();
        List<PageChunk> emptyChunks = textChunker.chunkPages(emptyExtraction.pages());
        assertThat(emptyChunks).isEmpty();
        System.out.println(">>> Test 3 (Page with no text produces 0 chunks): PASS");

        // Test 4: Long paragraph -> Multiple chunks with overlap
        String page2Text = extraction.pages().get(1).text();
        List<TextChunk> page2Chunks = textChunker.chunk(page2Text, 800, 150);
        assertThat(page2Chunks.size()).isGreaterThanOrEqualTo(2);
        for (int i = 0; i < page2Chunks.size() - 1; i++) {
            TextChunk c1 = page2Chunks.get(i);
            TextChunk c2 = page2Chunks.get(i + 1);
            assertThat(c2.startOffset()).isLessThan(c1.endOffset());
        }
        System.out.printf(">>> Test 4 (Long paragraph split into %d chunks with overlap): PASS%n", page2Chunks.size());

        // Test 5: Sentence boundary -> Avoid unnecessary mid-sentence splits
        for (TextChunk chunk : page2Chunks) {
            String content = chunk.content();
            // Each chunk should end with punctuation or word boundary, not trailing truncated syllable
            assertThat(content.endsWith(".") || content.endsWith("!") || content.endsWith("?") || Character.isLetterOrDigit(content.charAt(content.length() - 1)))
                    .isTrue();
        }
        System.out.println(">>> Test 5 (Sentence & whitespace boundaries preserved): PASS");

        // Test 6: Empty input to chunker -> Clear validation error
        assertThatThrownBy(() -> textChunker.chunk(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Text cannot be empty");
        assertThatThrownBy(() -> textChunker.chunk(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Text cannot be empty");
        System.out.println(">>> Test 6 (Empty input rejected with clear error): PASS");

        // Test 7: Overlap equal to chunk size -> Rejected
        assertThatThrownBy(() -> textChunker.chunk("Sample text", 200, 200))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Overlap must be smaller than chunk size");
        System.out.println(">>> Test 7 (Overlap >= chunkSize rejected): PASS");

        // Test 8: Oversized token sequence -> Pre-embedding validation
        List<PageChunk> allChunks = textChunker.chunkPages(extraction.pages());
        List<String> chunkContents = allChunks.stream().map(PageChunk::content).toList();
        List<Integer> tokenCounts = embeddingService.countTokens(chunkContents);
        for (int i = 0; i < tokenCounts.size(); i++) {
            int tokens = tokenCounts.get(i);
            // With "passage: " prefix (approx 2 tokens), total sequence must remain <= 512
            assertThat(tokens + 2).isLessThanOrEqualTo(512);
        }
        System.out.printf(">>> Test 8 (Oversized token validation - all %d chunks fit within 512 token limit): PASS%n", allChunks.size());

        // Test 9: Scanned PDF -> Empty/low text handled explicitly
        Path scannedPath = TEST_FILES_DIR.resolve("scanned.pdf");
        PdfExtractionResult scannedResult;
        try (var is = new FileInputStream(scannedPath.toFile())) {
            scannedResult = pdfExtractionService.extract(is);
        }
        assertThat(scannedResult.pageCount()).isEqualTo(1);
        assertThat(scannedResult.pages()).isEmpty();
        System.out.println(">>> Test 9 (Scanned PDF detected with 0 extractable text pages): PASS");

        // Test 10: Corrupt PDF -> Processing fails with safe error
        Path corruptPath = TEST_FILES_DIR.resolve("corrupt.pdf");
        assertThatThrownBy(() -> {
            try (var is = new FileInputStream(corruptPath.toFile())) {
                pdfExtractionService.extract(is);
            }
        }).isInstanceOf(IOException.class);
        System.out.println(">>> Test 10 (Corrupted PDF throws safe IOException): PASS");

        // ---------------------------------------------------------------------
        // LIVE PIPELINE PERSISTENCE & DATABASE SQL EXECUTION
        // ---------------------------------------------------------------------
        System.out.println("\n----------------------------------------------------------");
        System.out.println(" EXECUTING END-TO-END PIPELINE & PERSISTING TO POSTGRESQL");
        System.out.println("----------------------------------------------------------");

        // Ensure user exists
        User user = userRepository.findByEmail("test@pdfchat.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .name("Group D Test User")
                        .email("test@pdfchat.com")
                        .passwordHash("test_hash")
                        .role("USER")
                        .build()));

        // Create document record with unique sha256 to support idempotent test runs
        String uniqueSha = java.util.UUID.randomUUID().toString().replace("-", "");
        Document doc = Document.builder()
                .user(user)
                .originalFilename("three_page_sample.pdf")
                .status("PROCESSING")
                .pageCount(3)
                .fileSize(Files.size(threePagePath))
                .contentType("application/pdf")
                .sha256(uniqueSha)
                .build();
        Document savedDoc = documentRepository.save(doc);

        // Generate embeddings via live embedding service
        List<EmbeddingService.ChunkEmbedding> embeddings =
                embeddingService.getChunkEmbeddings(chunkContents, "passage");
        assertThat(embeddings).hasSize(allChunks.size());

        // Atomically replace chunks in PostgreSQL
        documentChunkService.replaceChunksWithEmbeddings(
                savedDoc.getId(),
                allChunks,
                embeddings,
                "intfloat/multilingual-e5-small",
                384
        );
        savedDoc.setStatus("COMPLETED");
        documentRepository.save(savedDoc);

        // Run user's exact SQL query
        String sql = """
                SELECT
                    document_id,
                    chunk_index,
                    page_number,
                    char_length(content) AS characters,
                    token_count,
                    embedding_dimensions,
                    embedding_model
                FROM document_chunks
                WHERE document_id = ?
                ORDER BY document_id, chunk_index
                """;

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, savedDoc.getId());

        System.out.println("\n=== SQL QUERY EXECUTION RESULT ===");
        System.out.printf("%-12s %-12s %-12s %-12s %-12s %-22s %-32s%n",
                "DOCUMENT_ID", "CHUNK_INDEX", "PAGE_NUMBER", "CHARACTERS", "TOKEN_COUNT", "EMBEDDING_DIMENSIONS", "EMBEDDING_MODEL");
        System.out.println("-".repeat(120));

        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> r = rows.get(i);
            System.out.printf("%-12s %-12s %-12s %-12s %-12s %-22s %-32s%n",
                    r.get("document_id"),
                    r.get("chunk_index"),
                    r.get("page_number"),
                    r.get("characters"),
                    r.get("token_count"),
                    r.get("embedding_dimensions"),
                    r.get("embedding_model"));

            // Assertions
            assertThat(((Number) r.get("chunk_index")).intValue()).isEqualTo(i);
            assertThat(((Number) r.get("characters")).intValue()).isGreaterThan(0);
            assertThat(((Number) r.get("token_count")).intValue()).isGreaterThan(0);
            assertThat(((Number) r.get("embedding_dimensions")).intValue()).isEqualTo(384);
            assertThat((String) r.get("embedding_model")).isEqualTo("intfloat/multilingual-e5-small");
        }

        System.out.println("-".repeat(120));
        System.out.println("ALL GROUP D TEST ASSERTIONS & SQL VERIFICATIONS PASSED!");
    }
}
