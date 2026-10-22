package com.pdfchat.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.dto.SearchRequest;
import com.pdfchat.dto.SearchResponse;
import com.pdfchat.dto.SearchResult;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.HybridSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class SearchControllerTest {

    private MockMvc mockMvc;

    @Mock
    private HybridSearchService hybridSearchService;

    @InjectMocks
    private SearchController searchController;

    private ObjectMapper objectMapper;
    private UserPrincipal testPrincipal;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(searchController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        objectMapper = new ObjectMapper();

        testPrincipal = UserPrincipal.create(1L, "user@pdfchat.com", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(testPrincipal, null, testPrincipal.getAuthorities())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/search should return HTTP 200 with ranked results and safe fields")
    void shouldReturn200ForValidSearch() throws Exception {
        SearchRequest request = SearchRequest.builder()
                .query("Spring Boot dependency injection")
                .limit(5)
                .build();

        SearchResult result1 = SearchResult.builder()
                .chunkId(101L)
                .documentId(1L)
                .filename("spring_guide.pdf")
                .pageNumber(3)
                .chunkIndex(2)
                .content("Spring Boot provides inversion of control...")
                .vectorRank(1)
                .keywordRank(2)
                .rrfScore(0.0325)
                .build();

        SearchResponse response = SearchResponse.of("Spring Boot dependency injection", List.of(result1));

        when(hybridSearchService.search(any(SearchRequest.class), eq(1L)))
                .thenReturn(response);

        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.query").value("Spring Boot dependency injection"))
                .andExpect(jsonPath("$.totalResults").value(1))
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results[0].chunkId").value(101))
                .andExpect(jsonPath("$.results[0].documentId").value(1))
                .andExpect(jsonPath("$.results[0].filename").value("spring_guide.pdf"))
                .andExpect(jsonPath("$.results[0].pageNumber").value(3))
                .andExpect(jsonPath("$.results[0].content").value("Spring Boot provides inversion of control..."))
                .andExpect(jsonPath("$.results[0].vectorRank").value(1))
                .andExpect(jsonPath("$.results[0].keywordRank").value(2))
                .andExpect(jsonPath("$.results[0].rrfScore").value(0.0325))
                .andExpect(jsonPath("$.results[0].embedding").doesNotExist())
                .andExpect(jsonPath("$.results[0].user").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/search with blank query should return HTTP 400 Bad Request")
    void shouldReturn400ForBlankQuery() throws Exception {
        SearchRequest request = SearchRequest.builder()
                .query("   ")
                .build();

        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("POST /api/search without authentication should return HTTP 401 Unauthorized")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        SecurityContextHolder.clearContext();

        SearchRequest request = SearchRequest.builder()
                .query("valid query")
                .build();

        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("POST /api/search with limit out of bounds should return HTTP 400 Bad Request")
    void shouldReturn400ForInvalidLimit() throws Exception {
        SearchRequest request = SearchRequest.builder()
                .query("valid query")
                .limit(25)
                .build();

        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(containsString("Limit must be between 1 and 20")));
    }

    @Test
    @DisplayName("POST /api/search with non-existent or inaccessible document ID should return HTTP 404 Not Found (oracle eliminated)")
    void shouldReturn404ForInaccessibleOrNonExistentDocument() throws Exception {
        SearchRequest request = SearchRequest.builder()
                .query("valid query")
                .documentIds(List.of(999L))
                .build();

        when(hybridSearchService.search(any(SearchRequest.class), eq(1L)))
                .thenThrow(new ResourceNotFoundException("Document not found with id: 999"));

        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("Document not found")));
    }
}
