package com.pdfchat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO containing the LLM-generated grounded answer and supporting citations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatResponse {

    private String query;
    private String answer;
    private List<Citation> citations;
    private boolean grounded;
    private Integer retrievedChunksCount;
    private Long sessionId;
    private Long userMessageId;
    private Long assistantMessageId;
}
