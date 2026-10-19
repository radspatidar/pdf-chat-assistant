package com.pdfchat.controller;

import com.pdfchat.dto.DocumentResponse;
import com.pdfchat.entity.Document;
import com.pdfchat.service.DocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping("/upload")
    public ResponseEntity<DocumentResponse> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam("userId") Long userId
    ) throws Exception {
        log.info("Received upload request for file='{}' (size={} bytes) from userId={}",
                file.getOriginalFilename(), file.getSize(), userId);

        Document document = documentService.uploadDocument(file, userId);

        HttpStatus status = "COMPLETED".equals(document.getStatus()) ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status)
                .body(DocumentResponse.from(document));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> getDocument(
            @PathVariable("id") Long id,
            @RequestParam("userId") Long userId
    ) {
        log.debug("Fetching document id={} for userId={}", id, userId);

        Document document = documentService.getDocumentById(id, userId);
        int chunkCount = documentService.getChunkCount(id);

        return ResponseEntity.ok(DocumentResponse.from(document, chunkCount));
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<DocumentResponse> getDocumentStatus(
            @PathVariable("id") Long id,
            @RequestParam("userId") Long userId
    ) {
        log.debug("Fetching document status for id={} (userId={})", id, userId);

        Document document = documentService.getDocumentById(id, userId);
        int chunkCount = documentService.getChunkCount(id);

        return ResponseEntity.ok(DocumentResponse.from(document, chunkCount));
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<DocumentResponse> retryDocument(
            @PathVariable("id") Long id,
            @RequestParam("userId") Long userId
    ) {
        log.info("Received retry request for document id={} from userId={}", id, userId);

        Document document = documentService.retryProcessing(id, userId);
        return ResponseEntity.accepted()
                .body(DocumentResponse.from(document));
    }

    @GetMapping
    public ResponseEntity<List<DocumentResponse>> getUserDocuments(
            @RequestParam("userId") Long userId
    ) {
        log.debug("Listing documents for userId={}", userId);

        List<Document> documents = documentService.getUserDocuments(userId);
        List<DocumentResponse> responses = documents.stream()
                .map(doc -> DocumentResponse.from(doc, documentService.getChunkCount(doc.getId())))
                .toList();

        return ResponseEntity.ok(responses);
    }
}
