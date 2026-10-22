package com.pdfchat.controller;

import com.pdfchat.dto.DocumentResponse;
import com.pdfchat.entity.Document;
import com.pdfchat.security.SecurityUtils;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.DocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * REST controller managing document upload, processing status, and retrieval.
 * All authorization is derived strictly from the authenticated security principal.
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping("/upload")
    public ResponseEntity<DocumentResponse> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal principal
    ) throws Exception {
        Long authenticatedUserId = resolveUserId(principal);

        log.info("Received upload request for file='{}' (size={} bytes) from authenticatedUserId={}",
                file.getOriginalFilename(), file.getSize(), authenticatedUserId);

        Document document = documentService.uploadDocument(file, authenticatedUserId);

        HttpStatus status = "COMPLETED".equals(document.getStatus()) ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status)
                .body(DocumentResponse.from(document));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> getDocument(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long authenticatedUserId = resolveUserId(principal);
        log.debug("Fetching document id={} for authenticatedUserId={}", id, authenticatedUserId);

        Document document = documentService.getDocumentById(id, authenticatedUserId);
        int chunkCount = documentService.getChunkCount(id);

        return ResponseEntity.ok(DocumentResponse.from(document, chunkCount));
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<DocumentResponse> getDocumentStatus(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long authenticatedUserId = resolveUserId(principal);
        log.debug("Fetching document status for id={} (authenticatedUserId={})", id, authenticatedUserId);

        Document document = documentService.getDocumentById(id, authenticatedUserId);
        int chunkCount = documentService.getChunkCount(id);

        return ResponseEntity.ok(DocumentResponse.from(document, chunkCount));
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<DocumentResponse> retryDocument(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long authenticatedUserId = resolveUserId(principal);
        log.info("Received retry request for document id={} from authenticatedUserId={}", id, authenticatedUserId);

        Document document = documentService.retryProcessing(id, authenticatedUserId);
        return ResponseEntity.accepted()
                .body(DocumentResponse.from(document));
    }

    @GetMapping
    public ResponseEntity<List<DocumentResponse>> getUserDocuments(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long authenticatedUserId = resolveUserId(principal);
        log.debug("Listing documents for authenticatedUserId={}", authenticatedUserId);

        List<Document> documents = documentService.getUserDocuments(authenticatedUserId);
        List<DocumentResponse> responses = documents.stream()
                .map(doc -> DocumentResponse.from(doc, documentService.getChunkCount(doc.getId())))
                .toList();

        return ResponseEntity.ok(responses);
    }

    private Long resolveUserId(UserPrincipal principal) {
        if (principal != null && principal.getId() != null) {
            return principal.getId();
        }
        if (SecurityUtils.isAuthenticated()) {
            return SecurityUtils.getAuthenticatedUserId();
        }
        throw new SecurityException("Full authentication is required to access this resource");
    }
}
