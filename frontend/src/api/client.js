/**
 * PDF Chat Assistant — Centralized HTTP & API Client
 *
 * Handles base URL configuration, JWT Authorization headers,
 * JSON serialization, XHR progress reporting for uploads,
 * and standard backend ErrorResponse parsing.
 */

const BASE_URL = import.meta.env.VITE_API_BASE_URL || '';
const TOKEN_KEY = 'pdfchat_token';

/**
 * Get current stored JWT token.
 * @returns {string|null}
 */
export function getStoredToken() {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch (err) {
    console.error('Failed to read token from localStorage', err);
    return null;
  }
}

/**
 * Set stored JWT token.
 * @param {string} token
 */
export function setStoredToken(token) {
  try {
    if (token) {
      localStorage.setItem(TOKEN_KEY, token);
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
  } catch (err) {
    console.error('Failed to update token in localStorage', err);
  }
}

/**
 * Clear stored token.
 */
export function clearStoredToken() {
  try {
    localStorage.removeItem(TOKEN_KEY);
  } catch (err) {
    console.error('Failed to clear token from localStorage', err);
  }
}

/**
 * Standard API error class encapsulating backend ErrorResponse.
 */
export class ApiError extends Error {
  /**
   * @param {string} message
   * @param {number} status
   * @param {string} [errorCode]
   * @param {any} [details]
   */
  constructor(message, status, errorCode = 'ERROR', details = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.errorCode = errorCode;
    this.details = details;
  }
}

/**
 * Perform a JSON HTTP request.
 *
 * @param {string} endpoint - e.g. "/api/documents"
 * @param {RequestInit} [options={}]
 * @returns {Promise<any>}
 */
export async function apiRequest(endpoint, options = {}) {
  const url = `${BASE_URL}${endpoint}`;
  const headers = new Headers(options.headers || {});

  // Add auth header if token exists and not already provided
  const token = getStoredToken();
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  // Set default JSON Content-Type if request has body and not FormData
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  let response;
  try {
    response = await fetch(url, {
      ...options,
      headers,
    });
  } catch (networkErr) {
    throw new ApiError(
      'Unable to connect to server. Please check your network or ensure backend is running.',
      0,
      'NETWORK_ERROR'
    );
  }

  // Handle 401 Unauthorized globally
  if (response.status === 401) {
    clearStoredToken();
    window.dispatchEvent(new CustomEvent('pdfchat:unauthorized'));
  }

  // Parse response body
  const contentType = response.headers.get('content-type') || '';
  let data = null;

  if (contentType.includes('application/json')) {
    try {
      data = await response.json();
    } catch (e) {
      data = null;
    }
  } else {
    data = await response.text();
  }

  if (!response.ok) {
    let errorMessage = 'An unexpected error occurred.';
    let errorCode = 'HTTP_' + response.status;

    if (data && typeof data === 'object') {
      if (data.message) errorMessage = data.message;
      if (data.error) errorCode = data.error;
    } else if (typeof data === 'string' && data.trim()) {
      errorMessage = data.trim();
    }

    throw new ApiError(errorMessage, response.status, errorCode, data);
  }

  return data;
}

/**
 * Upload a file with real XMLHttpRequest progress tracking.
 *
 * @param {string} endpoint
 * @param {File} file
 * @param {string} fieldName - Default 'file'
 * @param {function(number):void} [onProgress] - Receives percentage (0 to 100)
 * @returns {Promise<any>}
 */
export function apiUpload(endpoint, file, fieldName = 'file', onProgress = null) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    const url = `${BASE_URL}${endpoint}`;

    xhr.open('POST', url, true);

    const token = getStoredToken();
    if (token) {
      xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    }

    if (onProgress && xhr.upload) {
      xhr.upload.onprogress = (event) => {
        if (event.lengthComputable) {
          const percent = Math.round((event.loaded / event.total) * 100);
          onProgress(percent);
        }
      };
    }

    xhr.onload = () => {
      let data = null;
      const contentType = xhr.getResponseHeader('content-type') || '';
      if (contentType.includes('application/json')) {
        try {
          data = JSON.parse(xhr.responseText);
        } catch (e) {
          data = null;
        }
      } else {
        data = xhr.responseText;
      }

      if (xhr.status === 401) {
        clearStoredToken();
        window.dispatchEvent(new CustomEvent('pdfchat:unauthorized'));
      }

      if (xhr.status >= 200 && xhr.status < 300) {
        resolve(data);
      } else {
        let errorMessage = 'Upload failed.';
        let errorCode = 'HTTP_' + xhr.status;

        if (data && typeof data === 'object') {
          if (data.message) errorMessage = data.message;
          if (data.error) errorCode = data.error;
        } else if (xhr.status === 413) {
          errorMessage = 'Uploaded file exceeds maximum permitted size (20 MB).';
          errorCode = 'PAYLOAD_TOO_LARGE';
        }

        reject(new ApiError(errorMessage, xhr.status, errorCode, data));
      }
    };

    xhr.onerror = () => {
      reject(
        new ApiError(
          'Network error occurred during file upload. Check your connection.',
          0,
          'NETWORK_ERROR'
        )
      );
    };

    const formData = new FormData();
    formData.append(fieldName, file);

    xhr.send(formData);
  });
}
