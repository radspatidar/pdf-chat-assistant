package com.pdfchat.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class EmbeddingService {

    private final RestClient restClient;
    private final String modelName;
    private final int dimensions;

    @org.springframework.beans.factory.annotation.Autowired
    public EmbeddingService(
            @Value("${embedding.service-url}") String serviceUrl,
            @Value("${embedding.model}") String modelName,
            @Value("${embedding.dimensions}") int dimensions
    ) {
        this(RestClient.builder()
                .baseUrl(serviceUrl)
                .requestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory())
                .build(), modelName, dimensions);
    }

    public EmbeddingService(RestClient restClient, String modelName, int dimensions) {
        this.restClient = restClient;
        this.modelName = modelName;
        this.dimensions = dimensions;
    }

    public List<float[]> getEmbeddings(List<String> texts, String inputType) {
        return getChunkEmbeddings(texts, inputType).stream()
                .map(ChunkEmbedding::embedding)
                .toList();
    }

    public List<Integer> countTokens(List<String> texts) {
        Map<String, Object> request = Map.of("texts", texts);
        TokenCountResponse response = restClient.post()
                .uri("/v1/count-tokens")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(TokenCountResponse.class);

        if (response == null || response.counts() == null) {
            throw new RuntimeException("Failed to retrieve token counts from embedding service");
        }
        return response.counts();
    }

    public List<ChunkEmbedding> getChunkEmbeddings(List<String> texts, String inputType) {
        Map<String, Object> request = Map.of(
                "texts", texts,
                "input_type", inputType
        );

        EmbeddingResponse response = restClient.post()
                .uri("/v1/embeddings")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(EmbeddingResponse.class);

        if (response == null || response.data() == null) {
            throw new RuntimeException("Received empty response from embedding service");
        }

        if (!modelName.equals(response.model())) {
            throw new RuntimeException("Model mismatch: expected " + modelName + ", got " + response.model());
        }

        if (response.dimensions() != dimensions) {
            throw new RuntimeException("Dimension mismatch: expected " + dimensions + ", got " + response.dimensions());
        }

        if (response.data().size() != texts.size()) {
            throw new RuntimeException("Vector count mismatch: expected " + texts.size() + ", got " + response.data().size());
        }

        return response.data().stream()
                .sorted((a, b) -> Integer.compare(a.index(), b.index()))
                .map(data -> new ChunkEmbedding(validateVector(data.embedding()), data.tokenCount()))
                .toList();
    }

    private float[] validateVector(List<Double> vectorList) {
        if (vectorList == null || vectorList.size() != dimensions) {
            throw new RuntimeException("Invalid vector length: " + (vectorList == null ? "null" : vectorList.size()));
        }
        float[] vector = new float[dimensions];
        for (int i = 0; i < dimensions; i++) {
            Double val = vectorList.get(i);
            if (val == null || Double.isInfinite(val) || Double.isNaN(val)) {
                throw new RuntimeException("Invalid vector value at index " + i + ": " + val);
            }
            vector[i] = val.floatValue();
        }
        return vector;
    }

    public record ChunkEmbedding(
            float[] embedding,
            Integer tokenCount
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmbeddingResponse(
            String model,
            int dimensions,
            List<EmbeddingData> data
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmbeddingData(
            int index,
            @JsonProperty("token_count") Integer tokenCount,
            List<Double> embedding
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TokenCountResponse(
            List<Integer> counts
    ) {}
}
