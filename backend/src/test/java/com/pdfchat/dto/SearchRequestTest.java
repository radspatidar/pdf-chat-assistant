package com.pdfchat.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchRequestTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            validator = factory.getValidator();
        }
    }

    @Test
    @DisplayName("Valid SearchRequest should pass Jakarta Bean Validation and programmatic validate()")
    void validSearchRequestShouldPass() {
        SearchRequest req = SearchRequest.builder()
                .query("Spring Boot dependency injection")
                .documentIds(List.of(1L, 2L, 3L))
                .limit(10)
                .build();

        Set<ConstraintViolation<SearchRequest>> violations = validator.validate(req);
        assertThat(violations).isEmpty();
        req.validate(); // no exception
        assertThat(req.getQuery()).isEqualTo("Spring Boot dependency injection");
        assertThat(req.getLimit()).isEqualTo(10);
    }

    @Test
    @DisplayName("SearchRequest query trimming and default limit")
    void queryTrimmingAndDefaultLimit() {
        SearchRequest req = SearchRequest.builder()
                .query("   neural search with pgvector   ")
                .limit(null)
                .build();

        assertThat(req.getQuery()).isEqualTo("neural search with pgvector");
        assertThat(req.getLimit()).isEqualTo(5);
        req.validate();
    }

    @Test
    @DisplayName("Blank query should be rejected")
    void blankQueryShouldFail() {
        SearchRequest nullQuery = SearchRequest.builder().query(null).build();
        assertThat(validator.validate(nullQuery)).isNotEmpty();
        assertThatThrownBy(nullQuery::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");

        SearchRequest emptyQuery = SearchRequest.builder().query("   ").build();
        assertThat(validator.validate(emptyQuery)).isNotEmpty();
        assertThatThrownBy(emptyQuery::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");
    }

    @Test
    @DisplayName("Limit out of bounds (< 1 or > 20) should be rejected")
    void invalidLimitShouldFail() {
        SearchRequest tooSmall = SearchRequest.builder().query("test").limit(0).build();
        assertThat(validator.validate(tooSmall)).isNotEmpty();
        assertThatThrownBy(tooSmall::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Limit must be between 1 and 20");

        SearchRequest tooLarge = SearchRequest.builder().query("test").limit(21).build();
        assertThat(validator.validate(tooLarge)).isNotEmpty();
        assertThatThrownBy(tooLarge::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Limit must be between 1 and 20");
    }

    @Test
    @DisplayName("Document IDs with non-positive values should be rejected")
    void nonPositiveDocumentIdsShouldFail() {
        SearchRequest req = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(1L, -5L, 3L))
                .build();

        assertThat(validator.validate(req)).isNotEmpty();
        assertThatThrownBy(req::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    @DisplayName("Duplicate document IDs should be rejected")
    void duplicateDocumentIdsShouldFail() {
        SearchRequest req = SearchRequest.builder()
                .query("test")
                .documentIds(List.of(10L, 20L, 10L))
                .build();

        assertThat(validator.validate(req)).isNotEmpty();
        assertThatThrownBy(req::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unique");
    }

    @Test
    @DisplayName("Query exceeding 1000 characters should be rejected")
    void oversizedQueryShouldFail() {
        String longQuery = "a".repeat(1001);
        SearchRequest req = SearchRequest.builder().query(longQuery).build();

        assertThat(validator.validate(req)).isNotEmpty();
        assertThatThrownBy(req::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1000 characters");
    }
}
