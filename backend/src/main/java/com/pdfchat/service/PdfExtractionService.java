package com.pdfchat.service;

import com.pdfchat.service.pdf.PdfExtractionResult;
import com.pdfchat.service.pdf.PdfPage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Service
public class PdfExtractionService {

    public PdfExtractionResult extract(
            InputStream inputStream
    ) throws IOException {

        byte[] pdfBytes = inputStream.readAllBytes();

        try (PDDocument document =
                     Loader.loadPDF(pdfBytes)) {

            int pageCount =
                    document.getNumberOfPages();

            PDFTextStripper stripper =
                    new PDFTextStripper();

            List<PdfPage> pages =
                    new ArrayList<>();

            for (int page = 1;
                 page <= pageCount;
                 page++) {

                stripper.setStartPage(page);
                stripper.setEndPage(page);

                String text =
                        stripper.getText(document);

                if (text != null &&
                        !text.isBlank()) {

                    pages.add(
                            new PdfPage(
                                    page,
                                    text.trim()
                            )
                    );
                }
            }

            return new PdfExtractionResult(
                    pageCount,
                    pages
            );
        }
    }
}
