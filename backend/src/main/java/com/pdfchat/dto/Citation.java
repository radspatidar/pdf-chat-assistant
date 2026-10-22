package com.pdfchat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Citation metadata representing a specific document passage supporting the generated answer.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Citation {

    private Long chunkId;
    private Long documentId;
    private String filename;
    private Integer pageNumber;
    private Integer chunkIndex;
    private String snippet;
    private Double rrfScore;
}
