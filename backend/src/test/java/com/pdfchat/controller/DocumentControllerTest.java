package com.pdfchat.controller;

import com.pdfchat.entity.Document;
import com.pdfchat.entity.User;
import com.pdfchat.exception.ResourceNotFoundException;
import com.pdfchat.service.DocumentService;
import com.pdfchat.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;

@ExtendWith(MockitoExtension.class)
class DocumentControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DocumentService documentService;

    @InjectMocks
    private DocumentController documentController;

    private User testUser;
    private UserPrincipal testPrincipal;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(documentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("test@pdfchat.com");

        testPrincipal = UserPrincipal.create(1L, "test@pdfchat.com", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(testPrincipal, null, testPrincipal.getAuthorities())
        );
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET /api/documents without authentication should return HTTP 401 Unauthorized")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        SecurityContextHolder.clearContext();

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("POST /api/documents/upload should return 202 Accepted for new processing upload")
    void shouldReturnAcceptedForNewUpload() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", "%PDF-1.4 test".getBytes());

        Document doc = Document.builder()
                .id(100L)
                .originalFilename("report.pdf")
                .status("PROCESSING")
                .fileSize(1500L)
                .pageCount(5)
                .user(testUser)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(documentService.uploadDocument(any(), eq(1L))).thenReturn(doc);

        mockMvc.perform(multipart("/api/documents/upload")
                        .file(file)
                        .param("userId", "1"))
                .andExpect(status().isAccepted())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.originalFilename").value("report.pdf"))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.fileSize").value(1500))
                .andExpect(jsonPath("$.pageCount").value(5))
                .andExpect(jsonPath("$.passwordHash").doesNotExist()) // Verify sensitive fields are not leaked
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/documents/upload should return 200 OK for already completed duplicate")
    void shouldReturnOkForCompletedDuplicate() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", "%PDF-1.4 test".getBytes());

        Document doc = Document.builder()
                .id(100L)
                .originalFilename("report.pdf")
                .status("COMPLETED")
                .fileSize(1500L)
                .pageCount(5)
                .user(testUser)
                .build();

        when(documentService.uploadDocument(any(), eq(1L))).thenReturn(doc);

        mockMvc.perform(multipart("/api/documents/upload")
                        .file(file)
                        .param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("POST /api/documents/upload should return 400 Bad Request on validation error")
    void shouldReturnBadRequestOnValidationError() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "bad.txt", "text/plain", "Not a pdf".getBytes());

        when(documentService.uploadDocument(any(), eq(1L)))
                .thenThrow(new IllegalArgumentException("Only PDF files are allowed"));

        mockMvc.perform(multipart("/api/documents/upload")
                        .file(file)
                        .param("userId", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Only PDF files are allowed"))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("GET /api/documents/{id} should return 200 OK and chunkCount for owned document")
    void shouldReturnDocumentDetails() throws Exception {
        Document doc = Document.builder()
                .id(100L)
                .originalFilename("sample.pdf")
                .status("COMPLETED")
                .fileSize(2048L)
                .pageCount(4)
                .user(testUser)
                .build();

        when(documentService.getDocumentById(100L, 1L)).thenReturn(doc);
        when(documentService.getChunkCount(100L)).thenReturn(12);

        mockMvc.perform(get("/api/documents/100")
                        .param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.originalFilename").value("sample.pdf"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.chunkCount").value(12));
    }

    @Test
    @DisplayName("GET /api/documents/{id} should return 404 Not Found when document does not exist")
    void shouldReturnNotFoundWhenDocumentMissing() throws Exception {
        when(documentService.getDocumentById(999L, 1L))
                .thenThrow(new ResourceNotFoundException("Document not found with id: 999"));

        mockMvc.perform(get("/api/documents/999")
                        .param("userId", "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Document not found with id: 999"));
    }

    @Test
    @DisplayName("GET /api/documents/{id} should return 403 Forbidden on security access violation")
    void shouldReturnForbiddenWhenAccessDenied() throws Exception {
        when(documentService.getDocumentById(100L, 1L))
                .thenThrow(new SecurityException("Access denied: You do not own document with id: 100"));

        mockMvc.perform(get("/api/documents/100"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value(containsString("Access denied")));
    }

    @Test
    @DisplayName("GET /api/documents should return list of user documents")
    void shouldReturnUserDocumentsList() throws Exception {
        Document doc1 = Document.builder().id(1L).originalFilename("doc1.pdf").status("COMPLETED").user(testUser).build();
        Document doc2 = Document.builder().id(2L).originalFilename("doc2.pdf").status("PROCESSING").user(testUser).build();

        when(documentService.getUserDocuments(1L)).thenReturn(List.of(doc1, doc2));
        when(documentService.getChunkCount(1L)).thenReturn(5);
        when(documentService.getChunkCount(2L)).thenReturn(8);

        mockMvc.perform(get("/api/documents")
                        .param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].chunkCount").value(5))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].chunkCount").value(8));
    }
}
