package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.repository.DocumentChunkRepository;
import com.pdfchat.repository.DocumentChunkVectorRepository;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.pdfchat.event.DocumentUploadEvent;
import org.springframework.context.ApplicationEventPublisher;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final DocumentChunkVectorRepository chunkVectorRepository;
    private final UserRepository userRepository;
    private final CloudinaryService cloudinaryService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${embedding.model:intfloat/multilingual-e5-small}")
    private String embeddingModel;

    @Value("${embedding.dimensions:384}")
    private int embeddingDimensions;

    public Document uploadDocument(MultipartFile file, Long userId) throws Exception {
        validatePdf(file);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with id: " + userId));

        // Compute SHA-256 hash of PDF bytes
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest(file.getBytes());
        String sha256 = HexFormat.of().formatHex(hashBytes);

        // Check if document already exists for this user
        Optional<Document> existingDocOpt = documentRepository.findByUserIdAndSha256(userId, sha256);
        if (existingDocOpt.isPresent()) {
            Document existing = existingDocOpt.get();
            log.info("Duplicate document detected for userId={} with SHA-256={}", userId, sha256);

            // If previous processing failed, retry processing
            if ("FAILED".equals(existing.getStatus())) {
                log.info("Retrying processing for previously failed document id={}", existing.getId());
                existing.setStatus("PROCESSING");
                existing.setErrorMessage(null);
                Document updated = documentRepository.save(existing);
                eventPublisher.publishEvent(new DocumentUploadEvent(updated.getId()));
                return updated;
            }
            // Return existing document (COMPLETED or PROCESSING)
            return existing;
        }

        Document document = new Document();
        document.setOriginalFilename(file.getOriginalFilename());
        document.setFileSize(file.getSize());
        document.setContentType(file.getContentType());
        document.setStatus("PROCESSING");
        document.setUser(user);
        document.setSha256(sha256);

        String publicId = null;
        try {
            log.info("Uploading PDF '{}' to Cloudinary...", file.getOriginalFilename());
            Map<String, Object> uploadResult = cloudinaryService.uploadPdf(file);
            publicId = (String) uploadResult.get("public_id");
            document.setStorageUrl((String) uploadResult.get("secure_url"));
            document.setStoragePublicId(publicId);
        } catch (Exception e) {
            log.error("Cloudinary upload failed for file '{}': {}", file.getOriginalFilename(), e.getMessage(), e);
            throw new RuntimeException("Failed to upload document to cloud storage", e);
        }

        Document savedDocument;
        try {
            savedDocument = documentRepository.save(document);
        } catch (DataIntegrityViolationException ex) {
            // Concurrent request created record; clean up newly uploaded Cloudinary file and return existing
            log.warn("Unique constraint violation for userId={} and sha256={}. Cleaning up Cloudinary asset.",
                    userId, sha256);
            if (publicId != null) {
                try {
                    cloudinaryService.deleteFile(publicId);
                } catch (Exception deleteEx) {
                    log.error("Failed to clean up Cloudinary asset {}: {}", publicId, deleteEx.getMessage());
                }
            }
            return documentRepository.findByUserIdAndSha256(userId, sha256)
                    .orElseThrow(() -> ex);
        } catch (Exception ex) {
            // Clean up Cloudinary asset on unexpected DB error
            if (publicId != null) {
                try {
                    cloudinaryService.deleteFile(publicId);
                } catch (Exception deleteEx) {
                    log.error("Failed to clean up Cloudinary asset after DB failure {}: {}", publicId, deleteEx.getMessage());
                }
            }
            throw ex;
        }

        // Publish processing event
        eventPublisher.publishEvent(new DocumentUploadEvent(savedDocument.getId()));

        return savedDocument;
    }

    public Document retryProcessing(Long documentId, Long userId) {
        Document document = getDocumentById(documentId, userId);
        if (!"FAILED".equals(document.getStatus())) {
            throw new IllegalStateException("Only documents with status 'FAILED' can be retried (current status: " + document.getStatus() + ")");
        }

        log.info("Retrying processing for failed document id={} (userId={})", documentId, userId);
        document.setStatus("PROCESSING");
        document.setErrorMessage(null);
        Document updated = documentRepository.save(document);
        eventPublisher.publishEvent(new DocumentUploadEvent(updated.getId()));
        return updated;
    }

    public Document getDocumentById(Long documentId, Long userId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id: " + documentId));

        if (userId != null && !document.getUser().getId().equals(userId)) {
            throw new SecurityException("Access denied: You do not own document with id: " + documentId);
        }

        return document;
    }

    public List<Document> getUserDocuments(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new IllegalArgumentException("User not found with id: " + userId);
        }
        return documentRepository.findByUserId(userId);
    }

    public int getChunkCount(Long documentId) {
        return chunkRepository.countByDocumentId(documentId);
    }

    public boolean hasStaleEmbeddings(Long documentId) {
        int staleCount = chunkVectorRepository.countStaleEmbeddings(documentId, embeddingModel, embeddingDimensions);
        return staleCount > 0;
    }

    private void validatePdf(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("PDF file is required and cannot be empty");
        }

        String contentType = file.getContentType();
        if (contentType != null && !contentType.equalsIgnoreCase("application/pdf")
                && !contentType.equalsIgnoreCase("application/x-pdf")) {
            throw new IllegalArgumentException("Only PDF files are allowed (content type was " + contentType + ")");
        }

        if (file.getSize() > 20 * 1024 * 1024) {
            throw new IllegalArgumentException("PDF size must not exceed 20 MB (uploaded size: " +
                    (file.getSize() / (1024 * 1024)) + " MB)");
        }

        // Validate PDF signature (magic bytes: %PDF-)
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to read uploaded file bytes: " + e.getMessage(), e);
        }

        if (bytes.length < 5) {
            throw new IllegalArgumentException("File is too small to be a valid PDF document");
        }

        if (bytes[0] != 0x25 || bytes[1] != 0x50 || bytes[2] != 0x44 || bytes[3] != 0x46 || bytes[4] != 0x2D) {
            throw new IllegalArgumentException("Invalid file signature: file does not begin with '%PDF-' header");
        }

        // Structural validation using Apache PDFBox
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            if (doc.isEncrypted()) {
                throw new IllegalArgumentException("Encrypted or password-protected PDF files are not supported");
            }
            if (doc.getNumberOfPages() <= 0) {
                throw new IllegalArgumentException("PDF file contains 0 pages");
            }
        } catch (org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException e) {
            throw new IllegalArgumentException("Encrypted or password-protected PDF files are not supported", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("Malformed or corrupted PDF file: " + e.getMessage(), e);
        }
    }
}
