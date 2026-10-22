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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SearchRequest {

    @NotBlank(message = "Search query is required and cannot be blank")
    @Size(max = 1000, message = "Search query must not exceed 1000 characters")
    private String query;

    /**
     * Optional filter to restrict search to specific document IDs.
     */
    private List<@NotNull(message = "Document ID cannot be null") @Positive(message = "Document ID must be positive") Long> documentIds;

    /**
     * Maximum number of ranked results to return. Default is 5; allowed between 1 and 20.
     */
    @Min(value = 1, message = "Limit must be between 1 and 20")
    @Max(value = 20, message = "Limit must be between 1 and 20")
    @Builder.Default
    private Integer limit = 5;

    /**
     * Optional user ID for development testing until authentication is wired.
     */
    private Long userId;

    public String getQuery() {
        return query != null ? query.trim() : null;
    }

    public Integer getLimit() {
        return (limit == null) ? 5 : limit;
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

    /**
     * Programmatic validation method throwing IllegalArgumentException for direct invocations.
     */
    public void validate() {
        if (query == null || query.trim().isEmpty()) {
            throw new IllegalArgumentException("Search query is required and cannot be blank");
        }
        if (query.trim().length() > 1000) {
            throw new IllegalArgumentException("Search query must not exceed 1000 characters");
        }
        if (limit != null && (limit < 1 || limit > 20)) {
            throw new IllegalArgumentException("Limit must be between 1 and 20");
        }
        if (documentIds != null) {
            for (Long id : documentIds) {
                if (id == null || id <= 0) {
                    throw new IllegalArgumentException("Document ID must be a positive integer: " + id);
                }
            }
            if (new HashSet<>(documentIds).size() != documentIds.size()) {
                throw new IllegalArgumentException("Supplied document IDs must be unique");
            }
        }
    }
}
