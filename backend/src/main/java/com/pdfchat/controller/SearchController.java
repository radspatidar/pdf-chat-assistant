package com.pdfchat.controller;

import com.pdfchat.dto.SearchRequest;
import com.pdfchat.dto.SearchResponse;
import com.pdfchat.security.SecurityUtils;
import com.pdfchat.security.UserPrincipal;
import com.pdfchat.service.HybridSearchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller exposing hybrid vector and keyword search over processed documents.
 * All authorization is derived strictly from the authenticated security principal.
 */
@Slf4j
@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final HybridSearchService hybridSearchService;

    /**
     * Executes hybrid retrieval over documents owned by the authenticated user.
     * User identity is strictly derived from the verified security context.
     * Client-controlled identity parameters are not trusted for authorization.
     *
     * @param request   Search query, optional document IDs and limit
     * @param principal Authenticated user principal
     * @return SearchResponse with ranked chunk citations and RRF scores
     */
    @PostMapping
    public ResponseEntity<SearchResponse> search(
            @Valid @RequestBody SearchRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long authenticatedUserId = resolveUserId(principal);

        log.info("Received search request: query='{}', docIds={}, limit={}, authenticatedUserId={}",
                request.getQuery(), request.getDocumentIds(), request.getLimit(), authenticatedUserId);

        SearchResponse response = hybridSearchService.search(request, authenticatedUserId);
        return ResponseEntity.ok(response);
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
