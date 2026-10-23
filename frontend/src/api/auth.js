/**
 * Authentication API module
 */
import { apiRequest } from './client.js';

/**
 * Register a new user.
 *
 * @param {Object} data
 * @param {string} data.name - Full user name (max 100)
 * @param {string} data.email - Valid email address (max 150)
 * @param {string} data.password - Password (6 to 100 characters)
 * @returns {Promise<{token: string, tokenType: string, userId: number, email: string, name: string, role: string}>}
 */
export async function registerUser({ name, email, password }) {
  return apiRequest('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({ name, email, password }),
  });
}

/**
 * Login an existing user.
 *
 * @param {Object} credentials
 * @param {string} credentials.email - User email
 * @param {string} credentials.password - User password
 * @returns {Promise<{token: string, tokenType: string, userId: number, email: string, name: string, role: string}>}
 */
export async function loginUser({ email, password }) {
  return apiRequest('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  });
}
