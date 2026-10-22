package com.pdfchat.service;

import com.pdfchat.dto.*;
import com.pdfchat.exception.TooManyRequestsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orchestrates LLM-grounded document question answering.
 * Uses HybridSearchService as the sole authoritative retrieval source,
 * bounds context window budget, enforces concurrency limits via Semaphore,
 * validates model citations against candidate chunks, and applies robust abstention checks.
 */
@Slf4j
@Service
public class AnswerGenerationService {

    public static final String ABSTENTION_MESSAGE =
            "The provided documents do not contain enough information to answer this question.";

    public static final int MAX_CONTEXT_CHARS = 10000; // ~2,500 token budget for context

    private static final Pattern CITATION_PATTERN =
            Pattern.compile("\\[(?:Doc|Document)\\s*(\\d+)(?:,\\s*Page\\s*(\\d+))?(?:[^\\]]*)\\]", Pattern.CASE_INSENSITIVE);

    public static final String SYSTEM_INSTRUCTION =
            "You are an intelligent, strictly factual PDF document assistant.\n" +
            "Your task is to answer the user's question accurately using ONLY the provided document context passages.\n\n" +
            "Strict Grounding Rules:\n" +
            "1. Base your answer entirely on the facts directly stated in the context passages below. Do NOT assume, extrapolate, speculate, or introduce external knowledge.\n" +
            "2. If the provided context does not contain sufficient facts to answer the question, state exactly:\n" +
            "   \"The provided documents do not contain enough information to answer this question.\"\n" +
            "3. If only a partial answer is supported by the context, state what is known from the context and clarify what information is missing.\n" +
            "4. When referencing information, cite the source passage using its exact reference format: [Doc <documentId>, Page <pageNumber>].\n" +
            "5. Keep your tone objective, professional, and concise.";

    private final HybridSearchService hybridSearchService;
    private final ChatModel chatModel;
    private final Semaphore inferenceSemaphore;

    public AnswerGenerationService(
            HybridSearchService hybridSearchService,
            ChatModel chatModel,
            @Value("${chat.max-concurrency:2}") int maxConcurrency
    ) {
        this.hybridSearchService = hybridSearchService;
        this.chatModel = chatModel;
        this.inferenceSemaphore = new Semaphore(Math.max(1, maxConcurrency));
    }

    /**
     * Generates a grounded answer for the given query using retrieved PDF passages.
     *
     * @param request Validated chat request
     * @param userId  ID of the authenticated user
     * @return ChatResponse containing the grounded answer, validated citations, and grounding status
     */
    public ChatResponse generateAnswer(ChatRequest request, Long userId) {
        if (request == null) {
            throw new IllegalArgumentException("Chat request must not be null");
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("A valid user ID is required");
        }

        request.validate();

        // 1. Authoritative retrieval via Phase 7 Hybrid Search
        SearchRequest searchRequest = SearchRequest.builder()
                .query(request.getQuery())
                .documentIds(request.getDocumentIds())
                .limit(request.getTopK())
                .build();

        log.debug("Executing retrieval for authenticated user {}: query='{}', docIds={}, topK={}",
                userId, request.getQuery(), request.getDocumentIds(), request.getTopK());

        SearchResponse searchResponse = hybridSearchService.search(searchRequest, userId);
        List<SearchResult> searchResults = searchResponse != null ? searchResponse.getResults() : Collections.emptyList();

        // 2. Early abstention on empty retrieval (saves inference cycles and guarantees zero hallucination)
        if (searchResults == null || searchResults.isEmpty()) {
            log.info("No candidate passages retrieved for query '{}'. Returning early abstention.", request.getQuery());
            return ChatResponse.builder()
                    .query(request.getQuery())
                    .answer(ABSTENTION_MESSAGE)
                    .citations(Collections.emptyList())
                    .grounded(false)
                    .retrievedChunksCount(0)
                    .build();
        }

        // 3. Construct prompt with bounded context window
        String contextText = buildContextString(searchResults);
        String userPromptText = String.format("Context Passages:\n%s\n\nQuestion: %s\n\nAnswer:", contextText, request.getQuery());

        SystemMessage systemMessage = new SystemMessage(SYSTEM_INSTRUCTION);
        UserMessage userMessage = new UserMessage(userPromptText);
        Prompt prompt = new Prompt(List.of(systemMessage, userMessage));

        log.info("Sending grounded prompt to LLM (retrieved passages: {}, context chars: {})",
                searchResults.size(), contextText.length());

        // 4. Concurrency control via Semaphore to protect CPU and memory
        boolean acquired = false;
        String rawAnswer = "";
        try {
            acquired = inferenceSemaphore.tryAcquire(5, TimeUnit.SECONDS);
            if (!acquired) {
                log.warn("LLM inference semaphore capacity exceeded for user {}", userId);
                throw new TooManyRequestsException("AI inference service is at maximum capacity. Please retry shortly.");
            }

            org.springframework.ai.chat.model.ChatResponse aiResponse = chatModel.call(prompt);
            if (aiResponse != null && aiResponse.getResult() != null && aiResponse.getResult().getOutput() != null) {
                rawAnswer = aiResponse.getResult().getOutput().getText();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Inference interrupted while awaiting execution permit", e);
        } catch (Exception e) {
            if (e instanceof TooManyRequestsException) {
                throw e;
            }
            log.error("Error during LLM inference execution: {}", e.getMessage(), e);
            throw new RuntimeException("AI inference failure: " + e.getMessage(), e);
        } finally {
            if (acquired) {
                inferenceSemaphore.release();
            }
        }

        if (rawAnswer == null || rawAnswer.trim().isEmpty()) {
            rawAnswer = ABSTENTION_MESSAGE;
        }

        String cleanedAnswer = rawAnswer.trim();

        // 5. Evaluate grounding and extract/validate citations
        boolean abstained = isAbstentionAnswer(cleanedAnswer);
        boolean grounded = !abstained;

        List<Citation> citations = grounded
                ? extractAndValidateCitations(cleanedAnswer, searchResults, request.getQuery())
                : Collections.emptyList();

        return ChatResponse.builder()
                .query(request.getQuery())
                .answer(cleanedAnswer)
                .citations(citations)
                .grounded(grounded)
                .retrievedChunksCount(searchResults.size())
                .build();
    }

    private String buildContextString(List<SearchResult> results) {
        StringBuilder sb = new StringBuilder();
        int totalChars = 0;

        for (int i = 0; i < results.size(); i++) {
            SearchResult res = results.get(i);
            String entry = String.format("--- [Passage %d: Doc %d, Page %d, File: %s] ---\n%s\n\n",
                    i + 1, res.getDocumentId(), res.getPageNumber(), res.getFilename(), res.getContent().trim());

            if (totalChars + entry.length() > MAX_CONTEXT_CHARS && i > 0) {
                log.info("Clamping context passages to {} characters to preserve LLM context budget (included {} of {} passages)",
                        totalChars, i, results.size());
                break;
            }

            sb.append(entry);
            totalChars += entry.length();
        }
        return sb.toString();
    }

    /**
     * Matches citation markers in the answer against retrieved chunks, dropping any hallucinated references.
     * If no explicit bracket citations exist and the answer is grounded, returns the top retrieved chunks.
     */
    private List<Citation> extractAndValidateCitations(String answer, List<SearchResult> searchResults, String query) {
        if (searchResults == null || searchResults.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, List<SearchResult>> chunksByDoc = new HashMap<>();
        Map<String, List<SearchResult>> chunksByDocAndPage = new HashMap<>();
        Set<Long> validDocIds = new HashSet<>();

        for (SearchResult res : searchResults) {
            validDocIds.add(res.getDocumentId());
            chunksByDoc.computeIfAbsent(res.getDocumentId(), k -> new ArrayList<>()).add(res);
            String docPageKey = res.getDocumentId() + ":" + res.getPageNumber();
            chunksByDocAndPage.computeIfAbsent(docPageKey, k -> new ArrayList<>()).add(res);
        }

        Matcher matcher = CITATION_PATTERN.matcher(answer);
        Set<Long> matchedChunkIds = new LinkedHashSet<>();
        boolean foundExplicitCitations = false;

        while (matcher.find()) {
            try {
                Long docId = Long.parseLong(matcher.group(1));
                String pageStr = matcher.group(2);
                Integer pageNum = (pageStr != null && !pageStr.isBlank()) ? Integer.parseInt(pageStr) : null;

                // Anti-hallucination guard: Verify that cited docId exists among retrieved chunks
                if (!validDocIds.contains(docId)) {
                    log.warn("Model cited document id {} which is NOT in retrieved candidates (hallucination detected and dropped)", docId);
                    continue;
                }

                foundExplicitCitations = true;

                if (pageNum != null) {
                    String key = docId + ":" + pageNum;
                    List<SearchResult> matched = chunksByDocAndPage.get(key);
                    if (matched != null) {
                        for (SearchResult r : matched) {
                            matchedChunkIds.add(r.getChunkId());
                        }
                    } else {
                        List<SearchResult> docChunks = chunksByDoc.get(docId);
                        if (docChunks != null && !docChunks.isEmpty()) {
                            matchedChunkIds.add(docChunks.get(0).getChunkId());
                        }
                    }
                } else {
                    List<SearchResult> docChunks = chunksByDoc.get(docId);
                    if (docChunks != null) {
                        for (SearchResult r : docChunks) {
                            matchedChunkIds.add(r.getChunkId());
                        }
                    }
                }
            } catch (Exception e) {
                log.debug("Error parsing citation tag: {}", e.getMessage());
            }
        }

        List<Citation> citations = new ArrayList<>();
        if (foundExplicitCitations) {
            for (SearchResult res : searchResults) {
                if (matchedChunkIds.contains(res.getChunkId())) {
                    citations.add(createCitation(res, query));
                }
            }
        }
        return citations;
    }

    private Citation createCitation(SearchResult res, String query) {
        String content = res.getContent() != null ? res.getContent().trim() : "";
        String snippet = extractRelevantSnippet(content, query);

        return Citation.builder()
                .chunkId(res.getChunkId())
                .documentId(res.getDocumentId())
                .filename(res.getFilename())
                .pageNumber(res.getPageNumber())
                .chunkIndex(res.getChunkIndex())
                .snippet(snippet)
                .rrfScore(res.getRrfScore())
                .build();
    }

    private String extractRelevantSnippet(String content, String query) {
        if (content.length() <= 200) {
            return content;
        }

        String[] queryWords = query != null ? query.toLowerCase(Locale.ROOT).split("\\s+") : new String[0];
        int bestIdx = -1;
        String contentLower = content.toLowerCase(Locale.ROOT);

        for (String word : queryWords) {
            if (word.length() > 3) {
                int idx = contentLower.indexOf(word);
                if (idx >= 0) {
                    bestIdx = idx;
                    break;
                }
            }
        }

        int start = 0;
        int end = 200;

        if (bestIdx > 50) {
            start = Math.max(0, bestIdx - 40);
            end = Math.min(content.length(), start + 200);
            int nextSpace = content.indexOf(' ', start);
            if (nextSpace >= 0 && nextSpace < bestIdx) {
                start = nextSpace + 1;
            }
        }

        int lastSpace = content.lastIndexOf(' ', end);
        if (lastSpace > start + 100) {
            end = lastSpace;
        }

        String snippet = content.substring(start, end).trim();
        if (start > 0) snippet = "..." + snippet;
        if (end < content.length()) snippet = snippet + "...";
        return snippet;
    }

    public boolean isAbstentionAnswer(String answer) {
        if (answer == null || answer.trim().isEmpty()) {
            return true;
        }
        String clean = answer.trim();
        if (clean.equalsIgnoreCase(ABSTENTION_MESSAGE)) {
            return true;
        }
        String lower = clean.toLowerCase(Locale.ROOT);

        // Core definitive abstention declarations
        if (lower.contains("do not contain enough information to answer")
                || lower.contains("does not contain enough information to answer")
                || lower.contains("do not provide enough information to answer")
                || lower.contains("does not provide enough information to answer")
                || lower.contains("cannot answer this question based on the provided")
                || lower.contains("no information is provided in the documents")
                || lower.contains("the provided context does not contain enough information")
                || lower.contains("the provided documents do not contain enough information")
                || lower.contains("the provided passages do not contain enough information")
                || lower.contains("the provided passages do not contain information")
                || lower.contains("the provided documents do not contain information")
                || lower.contains("the provided context does not contain information")) {
            return true;
        }

        // Short negative responses (< 140 chars)
        if (clean.length() < 140) {
            if (lower.contains("insufficient information")
                    || lower.contains("not mentioned in the provided")
                    || lower.contains("not found in the provided")
                    || lower.contains("no mention of")
                    || lower.contains("not mentioned in the documents")) {
                return true;
            }
        }

        return false;
    }
}
