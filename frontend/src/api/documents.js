/**
 * Document Management API module
 */
import { apiRequest, apiUpload } from './client.js';

/**
 * @typedef {Object} DocumentResponse
 * @property {number} id
 * @property {string} originalFilename
 * @property {number|null} pageCount
 * @property {string} status - "PROCESSING" | "COMPLETED" | "FAILED"
 * @property {number} fileSize
 * @property {number|null} chunkCount
 * @property {string|null} errorMessage
 * @property {string} createdAt
 * @property {string} updatedAt
 */

/**
 * Fetch all documents owned by the authenticated user.
 *
 * @returns {Promise<DocumentResponse[]>}
 */
export async function getDocuments() {
  return apiRequest('/api/documents');
}

/**
 * Fetch specific document details by ID.
 *
 * @param {number|string} documentId
 * @returns {Promise<DocumentResponse>}
 */
export async function getDocumentById(documentId) {
  return apiRequest(`/api/documents/${documentId}`);
}

/**
 * Fetch document processing status.
 *
 * @param {number|string} documentId
 * @returns {Promise<DocumentResponse>}
 */
export async function getDocumentStatus(documentId) {
  return apiRequest(`/api/documents/${documentId}/status`);
}

/**
 * Upload a PDF file with multipart field name "file" and progress tracking.
 *
 * @param {File} file - PDF file to upload (max 20 MB)
 * @param {function(number):void} [onProgress] - Optional upload progress callback
 * @returns {Promise<DocumentResponse>}
 */
export async function uploadDocument(file, onProgress) {
  return apiUpload('/api/documents/upload', file, 'file', onProgress);
}

/**
 * Retry processing for a document with status "FAILED".
 *
 * @param {number|string} documentId
 * @returns {Promise<DocumentResponse>}
 */
export async function retryDocument(documentId) {
  return apiRequest(`/api/documents/${documentId}/retry`, {
    method: 'POST',
  });
}
