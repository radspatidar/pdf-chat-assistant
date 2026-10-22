package com.pdfchat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents one retrieved document chunk and its citation metadata.
 * Does not expose internal vectors, Cloudinary URLs, or user credentials.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SearchResult {

    private Long chunkId;
    private Long documentId;
    private String filename;
    private Integer pageNumber;
    private Integer chunkIndex;
    private String content;

    /**
     * 1-based rank in the vector nearest-neighbor candidate list (null if not in top vector results).
     */
    private Integer vectorRank;

    /**
     * 1-based rank in the keyword full-text candidate list (null if not in top keyword results).
     */
    private Integer keywordRank;

    /**
     * Combined Reciprocal Rank Fusion score.
     */
    private Double rrfScore;
}
