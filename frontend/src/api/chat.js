/**
 * PDF Chat Assistant — Chat API Module
 *
 * Communicates with Spring Boot backend POST /api/chat endpoint.
 * Conforms strictly to ChatRequest and ChatResponse DTOs.
 */
import { apiRequest } from './client.js';

/**
 * @typedef {Object} Citation
 * @property {number} [chunkId]
 * @property {number} [documentId]
 * @property {string} [filename]
 * @property {number} [pageNumber]
 * @property {number} [chunkIndex]
 * @property {string} [snippet]
 * @property {number} [rrfScore]
 */

/**
 * @typedef {Object} ChatResponse
 * @property {string} query
 * @property {string} answer
 * @property {boolean} grounded
 * @property {number} [retrievedChunksCount]
 * @property {number} [sessionId]
 * @property {number} [userMessageId]
 * @property {number} [assistantMessageId]
 * @property {Citation[]} [citations]
 */

/**
 * Send a document-grounded question to the chat RAG pipeline.
 *
 * @param {Object} params
 * @param {string} params.query - The user's question (1-1000 characters)
 * @param {number[]} [params.documentIds] - Optional array of document IDs to restrict retrieval to
 * @param {number} [params.topK=5] - Number of candidate chunks to retrieve (1-20, default 5)
 * @param {number|null} [params.sessionId] - Active session ID for multi-turn conversation
 * @returns {Promise<ChatResponse>}
 */
export async function sendChatMessage({ query, documentIds = null, topK = 5, sessionId = null }) {
  if (!query || !query.trim()) {
    throw new Error('Question query is required and cannot be blank');
  }

  const trimmedQuery = query.trim();
  if (trimmedQuery.length > 1000) {
    throw new Error('Question query must not exceed 1000 characters');
  }

  const validatedTopK = Number(topK);
  if (isNaN(validatedTopK) || validatedTopK < 1 || validatedTopK > 20) {
    throw new Error('TopK must be an integer between 1 and 20');
  }

  // Construct payload strictly matching ChatRequest DTO
  const payload = {
    query: trimmedQuery,
    topK: Math.round(validatedTopK),
  };

  // Only attach documentIds if an array with valid items is provided
  if (Array.isArray(documentIds) && documentIds.length > 0) {
    payload.documentIds = documentIds.map((id) => Number(id));
  }

  // Only attach sessionId if valid positive number
  if (sessionId != null && Number(sessionId) > 0) {
    payload.sessionId = Number(sessionId);
  }

  return apiRequest('/api/chat', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}
