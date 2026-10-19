package com.pdfchat.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EmbeddingServiceTest {

    private static final String MODEL_NAME = "intfloat/multilingual-e5-small";
    private static final int DIMENSIONS = 384;

    private EmbeddingService embeddingService;
    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();
        embeddingService = new EmbeddingService(restClient, MODEL_NAME, DIMENSIONS);
    }

    private String buildValidEmbeddingResponseJson(String model, int dimensions, int count) {
        StringBuilder dataArray = new StringBuilder();
        for (int i = 0; i < count; i++) {
            StringBuilder vec = new StringBuilder();
            for (int d = 0; d < dimensions; d++) {
                vec.append("0.05");
                if (d < dimensions - 1) vec.append(",");
            }
            dataArray.append(String.format("""
                {
                    "object": "embedding",
                    "index": %d,
                    "token_count": 12,
                    "embedding": [%s]
                }
            """, i, vec));
            if (i < count - 1) dataArray.append(",");
        }

        return String.format("""
            {
                "model": "%s",
                "dimensions": %d,
                "data": [%s]
            }
        """, model, dimensions, dataArray);
    }

    @Test
    @DisplayName("Should successfully parse embeddings and token counts on valid response")
    void shouldReturnEmbeddingsOnValidResponse() {
        String json = buildValidEmbeddingResponseJson(MODEL_NAME, DIMENSIONS, 1);

        mockServer.expect(requestTo("/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<EmbeddingService.ChunkEmbedding> embeddings =
                embeddingService.getChunkEmbeddings(List.of("Hello world"), "passage");

        mockServer.verify();
        assertThat(embeddings).hasSize(1);
        assertThat(embeddings.get(0).embedding()).hasSize(DIMENSIONS);
        assertThat(embeddings.get(0).tokenCount()).isEqualTo(12);
    }

    @Test
    @DisplayName("Should throw RuntimeException when model name does not match expected model")
    void shouldThrowOnModelMismatch() {
        String json = buildValidEmbeddingResponseJson("wrong-model/other-model", DIMENSIONS, 1);

        mockServer.expect(requestTo("/v1/embeddings"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> embeddingService.getChunkEmbeddings(List.of("Test text"), "passage"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Model mismatch: expected " + MODEL_NAME);
    }

    @Test
    @DisplayName("Should throw RuntimeException when vector dimensions do not match expected dimensions")
    void shouldThrowOnDimensionMismatch() {
        String json = buildValidEmbeddingResponseJson(MODEL_NAME, 768, 1);

        mockServer.expect(requestTo("/v1/embeddings"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> embeddingService.getChunkEmbeddings(List.of("Test text"), "passage"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Dimension mismatch: expected 384");
    }

    @Test
    @DisplayName("Should throw RuntimeException when embedding service returns HTTP 500 error")
    void shouldThrowOnServiceFailure() {
        mockServer.expect(requestTo("/v1/embeddings"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> embeddingService.getChunkEmbeddings(List.of("Test text"), "passage"))
                .isInstanceOf(Exception.class);
    }

    @Test
    @DisplayName("Should correctly retrieve token counts from /v1/count-tokens endpoint")
    void shouldCountTokensSuccessfully() {
        String tokenJson = """
            {
                "counts": [5, 14]
            }
        """;

        mockServer.expect(requestTo("/v1/count-tokens"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(tokenJson, MediaType.APPLICATION_JSON));

        List<Integer> counts = embeddingService.countTokens(List.of("Hello", "Paragraph two here"));

        mockServer.verify();
        assertThat(counts).containsExactly(5, 14);
    }
}
