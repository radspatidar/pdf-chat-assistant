package com.pdfchat.service;

import com.pdfchat.service.pdf.PdfExtractionResult;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfExtractionServiceTest {

    private PdfExtractionService extractionService;

    @BeforeEach
    void setUp() {
        extractionService = new PdfExtractionService();
    }

    private byte[] createPdfWithPages(String... pageTexts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (text != null && !text.isBlank()) {
                    try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                        stream.beginText();
                        stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        stream.newLineAtOffset(50, 700);
                        stream.showText(text);
                        stream.endText();
                    }
                }
            }
            document.save(out);
        }
        return out.toByteArray();
    }

    @Test
    @DisplayName("Should extract text and page metadata from a valid single-page PDF")
    void shouldExtractSinglePagePdf() throws IOException {
        byte[] pdfBytes = createPdfWithPages("Hello world from PDF test.");

        PdfExtractionResult result = extractionService.extract(new ByteArrayInputStream(pdfBytes));

        assertThat(result.pageCount()).isEqualTo(1);
        assertThat(result.pages()).hasSize(1);
        assertThat(result.pages().get(0).pageNumber()).isEqualTo(1);
        assertThat(result.pages().get(0).text()).contains("Hello world from PDF test.");
    }

    @Test
    @DisplayName("Should extract multiple pages preserving respective page numbers")
    void shouldExtractMultiplePages() throws IOException {
        byte[] pdfBytes = createPdfWithPages("Content on first page", "Content on second page");

        PdfExtractionResult result = extractionService.extract(new ByteArrayInputStream(pdfBytes));

        assertThat(result.pageCount()).isEqualTo(2);
        assertThat(result.pages()).hasSize(2);
        assertThat(result.pages().get(0).pageNumber()).isEqualTo(1);
        assertThat(result.pages().get(0).text()).contains("Content on first page");
        assertThat(result.pages().get(1).pageNumber()).isEqualTo(2);
        assertThat(result.pages().get(1).text()).contains("Content on second page");
    }

    @Test
    @DisplayName("Should return empty pages list when PDF pages contain no extractable text")
    void shouldHandleEmptyTextPages() throws IOException {
        // Create 2 blank pages without text
        byte[] pdfBytes = createPdfWithPages(null, "");

        PdfExtractionResult result = extractionService.extract(new ByteArrayInputStream(pdfBytes));

        assertThat(result.pageCount()).isEqualTo(2);
        assertThat(result.pages()).isEmpty();
    }

    @Test
    @DisplayName("Should throw IOException on malformed or corrupted PDF bytes")
    void shouldThrowOnMalformedPdf() {
        byte[] corruptBytes = "NOT_A_REAL_PDF_STREAM".getBytes();

        assertThatThrownBy(() -> extractionService.extract(new ByteArrayInputStream(corruptBytes)))
                .isInstanceOf(IOException.class);
    }
}
