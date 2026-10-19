package com.pdfchat.service.pdf;

import java.util.List;

public record PdfExtractionResult(
        int pageCount,
        List<PdfPage> pages
) {
}
