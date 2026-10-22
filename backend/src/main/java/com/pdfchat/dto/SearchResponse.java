package com.pdfchat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Encapsulates the hybrid search response containing the original query and ranked citation results.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SearchResponse {

    private String query;
    private List<SearchResult> results;
    private Integer totalResults;

    public static SearchResponse of(String query, List<SearchResult> results) {
        return SearchResponse.builder()
                .query(query)
                .results(results != null ? results : List.of())
                .totalResults(results != null ? results.size() : 0)
                .build();
    }
}
