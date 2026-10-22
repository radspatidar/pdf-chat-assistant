package com.pdfchat.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatRequestTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    @DisplayName("Valid ChatRequest should pass validation and default topK to 5")
    void shouldPassValidationWithDefaults() {
        ChatRequest request = ChatRequest.builder()
                .query("What is Spring Boot?")
                .build();

        assertThat(validator.validate(request)).isEmpty();
        assertThat(request.getTopK()).isEqualTo(5);
        request.validate();
    }

    @Test
    @DisplayName("Blank query should fail Bean Validation and programmatic validation")
    void shouldFailWhenQueryIsBlank() {
        ChatRequest request = ChatRequest.builder()
                .query("   ")
                .build();

        assertThat(validator.validate(request)).isNotEmpty();
        assertThatThrownBy(request::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Question query cannot be empty");
    }

    @Test
    @DisplayName("Query exceeding 1000 characters should fail validation")
    void shouldFailWhenQueryTooLong() {
        String longQuery = "a".repeat(1001);
        ChatRequest request = ChatRequest.builder()
                .query(longQuery)
                .build();

        assertThat(validator.validate(request)).isNotEmpty();
        assertThatThrownBy(request::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not exceed 1000 characters");
    }

    @Test
    @DisplayName("TopK out of bounds (< 1 or > 20) should fail validation")
    void shouldFailWhenTopKOutOfBounds() {
        ChatRequest reqLow = ChatRequest.builder()
                .query("test query")
                .topK(0)
                .build();
        assertThat(validator.validate(reqLow)).isNotEmpty();
        assertThatThrownBy(reqLow::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TopK must be between 1 and 20");

        ChatRequest reqHigh = ChatRequest.builder()
                .query("test query")
                .topK(21)
                .build();
        assertThat(validator.validate(reqHigh)).isNotEmpty();
        assertThatThrownBy(reqHigh::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TopK must be between 1 and 20");
    }

    @Test
    @DisplayName("Duplicate document IDs should fail custom validation")
    void shouldFailOnDuplicateDocumentIds() {
        ChatRequest request = ChatRequest.builder()
                .query("Valid query")
                .documentIds(Arrays.asList(1L, 2L, 1L))
                .build();

        assertThat(validator.validate(request)).isNotEmpty();
        assertThatThrownBy(request::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("contain no duplicates");
    }

    @Test
    @DisplayName("Non-positive document IDs should fail validation")
    void shouldFailOnNegativeDocumentId() {
        ChatRequest request = ChatRequest.builder()
                .query("Valid query")
                .documentIds(List.of(-1L))
                .build();

        assertThat(validator.validate(request)).isNotEmpty();
        assertThatThrownBy(request::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive non-null numbers");
    }
}
