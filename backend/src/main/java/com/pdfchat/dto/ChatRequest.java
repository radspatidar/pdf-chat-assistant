package com.pdfchat.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.List;

/**
 * Validated request DTO for document-grounded question answering.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatRequest {

    @NotBlank(message = "Question query is required and cannot be blank")
    @Size(max = 1000, message = "Question query must not exceed 1000 characters")
    private String query;

    /**
     * Optional filter to restrict retrieval and answers to specific document IDs.
     */
    private List<@NotNull(message = "Document ID cannot be null") @Positive(message = "Document ID must be positive") Long> documentIds;

    /**
     * Maximum number of document chunks to retrieve as context. Default 5 (between 1 and 20).
     */
    @Min(value = 1, message = "TopK must be between 1 and 20")
    @Max(value = 20, message = "TopK must be between 1 and 20")
    @Builder.Default
    private Integer topK = 5;

    /**
     * Optional existing conversation. Ownership is checked against JWT identity.
     */
    @Positive(message = "Session ID must be positive")
    private Long sessionId;

    /**
     * Legacy client field. Never accepted as an identity source.
     */
    @JsonIgnore
    private Long userId;

    public String getQuery() {
        return query != null ? query.trim() : null;
    }

    public Integer getTopK() {
        return (topK == null) ? 5 : topK;
    }

    @JsonIgnore
    @AssertTrue(message = "Supplied document IDs must be positive and unique")
    public boolean isDocumentIdsValid() {
        if (documentIds == null) {
            return true;
        }
        for (Long id : documentIds) {
            if (id == null || id <= 0) {
                return false;
            }
        }
        return new HashSet<>(documentIds).size() == documentIds.size();
    }

    public void validate() {
        if (query == null || query.trim().isEmpty()) {
            throw new IllegalArgumentException("Question query cannot be empty");
        }
        if (query.trim().length() > 1000) {
            throw new IllegalArgumentException("Question query must not exceed 1000 characters");
        }
        if (sessionId != null && sessionId <= 0) {
            throw new IllegalArgumentException("Session ID must be positive");
        }
        if (topK != null && (topK < 1 || topK > 20)) {
            throw new IllegalArgumentException("TopK must be between 1 and 20");
        }
        if (documentIds != null) {
            for (Long id : documentIds) {
                if (id == null || id <= 0) {
                    throw new IllegalArgumentException("Document IDs must be positive non-null numbers");
                }
            }
            if (new HashSet<>(documentIds).size() != documentIds.size()) {
                throw new IllegalArgumentException("Document IDs must be distinct and contain no duplicates");
            }
        }
    }
}
