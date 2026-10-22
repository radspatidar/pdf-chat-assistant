package com.pdfchat.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdfchat.dto.ChatRequest;
import com.pdfchat.dto.LoginRequest;
import com.pdfchat.dto.RegisterRequest;
import com.pdfchat.dto.SearchRequest;
import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.repository.DocumentRepository;
import com.pdfchat.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    private User userA;
    private User userB;
    private String tokenA;
    private String tokenB;
    private Document docUserB;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        userA = userRepository.save(User.builder()
                .name("Alice Tenant")
                .email("alice_" + suffix + "@example.com")
                .passwordHash("$2a$10$abcdefghijklmnopqrstuvwxyzABCDEF") // dummy bcrypt
                .role("USER")
                .build());

        userB = userRepository.save(User.builder()
                .name("Bob Tenant")
                .email("bob_" + suffix + "@example.com")
                .passwordHash("$2a$10$abcdefghijklmnopqrstuvwxyzABCDEF")
                .role("USER")
                .build());

        tokenA = jwtService.generateToken(userA.getId(), userA.getEmail(), userA.getRole());
        tokenB = jwtService.generateToken(userB.getId(), userB.getEmail(), userB.getRole());

        docUserB = documentRepository.save(Document.builder()
                .originalFilename("confidential_b.pdf")
                .status("COMPLETED")
                .fileSize(1024L)
                .pageCount(2)
                .user(userB)
                .build());
    }

    @Test
    @DisplayName("Unauthenticated requests to protected endpoints should return HTTP 401 Unauthorized")
    void unauthenticatedRequestsShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SearchRequest.builder().query("test").build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ChatRequest.builder().query("test").build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }

    @Test
    @DisplayName("Public endpoints (Actuator & Auth) should be accessible without authentication")
    void publicEndpointsShouldBeAccessibleWithoutAuth() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        String uniqueEmail = "reg_" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        RegisterRequest registerReq = RegisterRequest.builder()
                .name("New User")
                .email(uniqueEmail)
                .password("securePassword123")
                .build();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andExpect(jsonPath("$.email", is(uniqueEmail)));

        LoginRequest loginReq = LoginRequest.builder()
                .email(uniqueEmail)
                .password("securePassword123")
                .build();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()));
    }

    @Test
    @DisplayName("Impersonation attempt via userId parameter should be ignored in favor of authenticated principal")
    void impersonationAttemptShouldBeIgnored() throws Exception {
        // Alice authenticates with tokenA, but attempts to impersonate Bob by passing userId=userB.getId()
        SearchRequest request = SearchRequest.builder()
                .query("Inversion of Control")
                .build();

        // Alice has 0 completed documents, Bob has 1 completed document.
        // Because identity is strictly derived from tokenA, search evaluates Alice's tenant, returning 0 documents!
        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + tokenA)
                        .queryParam("userId", String.valueOf(userB.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalResults", is(0)));
    }

    @Test
    @DisplayName("Inaccessible document ID belonging to another user must return HTTP 404 Not Found (eliminating enumeration oracle)")
    void inaccessibleDocumentShouldReturn404() throws Exception {
        // Alice attempts to access Bob's document (docUserB)
        SearchRequest request = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(docUserB.getId()))
                .build();

        // Must return 404 (ResourceNotFoundException) identically to non-existent document 999999L
        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.message", containsString("Document not found with id: " + docUserB.getId())));

        // Verify non-existent document ID also returns 404 with identical structure
        SearchRequest nonExistentRequest = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(999999L))
                .build();

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nonExistentRequest)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)));
    }

    @Test
    @DisplayName("Cross-tenant search with omitted documentIds should strictly isolate tenants")
    void omittedDocumentIdsShouldStrictlyIsolateTenants() throws Exception {
        // Alice searches with omitted documentIds. Alice has 0 completed documents.
        SearchRequest request = SearchRequest.builder()
                .query("confidential")
                .build();

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalResults", is(0)))
                .andExpect(jsonPath("$.results", hasSize(0)));
    }
}
