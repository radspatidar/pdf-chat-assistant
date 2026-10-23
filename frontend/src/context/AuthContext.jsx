import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { getStoredToken, setStoredToken, clearStoredToken } from '../api/client.js';
import { loginUser, registerUser } from '../api/auth.js';

const USER_KEY = 'pdfchat_user';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, setTokenState] = useState(() => getStoredToken());
  const [user, setUserState] = useState(() => {
    try {
      const stored = localStorage.getItem(USER_KEY);
      return stored ? JSON.parse(stored) : null;
    } catch {
      return null;
    }
  });
  const [isLoading, setIsLoading] = useState(false);

  // Sync token and user into storage and state
  const handleAuthSuccess = useCallback((authResponse) => {
    const { token: jwtToken, userId, email, name, role } = authResponse;
    const userData = { userId, email, name, role };

    setStoredToken(jwtToken);
    try {
      localStorage.setItem(USER_KEY, JSON.stringify(userData));
    } catch (err) {
      console.error('Failed to store user profile in localStorage', err);
    }

    setTokenState(jwtToken);
    setUserState(userData);
  }, []);

  const login = useCallback(async (credentials) => {
    setIsLoading(true);
    try {
      const response = await loginUser(credentials);
      handleAuthSuccess(response);
      return response;
    } finally {
      setIsLoading(false);
    }
  }, [handleAuthSuccess]);

  const register = useCallback(async (userData) => {
    setIsLoading(true);
    try {
      const response = await registerUser(userData);
      handleAuthSuccess(response);
      return response;
    } finally {
      setIsLoading(false);
    }
  }, [handleAuthSuccess]);

  const logout = useCallback(() => {
    clearStoredToken();
    try {
      localStorage.removeItem(USER_KEY);
    } catch (err) {
      console.error('Failed to clear user from localStorage', err);
    }
    setTokenState(null);
    setUserState(null);
  }, []);

  // Listen for global 401 Unauthorized events from api client
  useEffect(() => {
    const handleUnauthorized = () => {
      logout();
    };

    window.addEventListener('pdfchat:unauthorized', handleUnauthorized);
    return () => {
      window.removeEventListener('pdfchat:unauthorized', handleUnauthorized);
    };
  }, [logout]);

  const value = {
    token,
    user,
    isAuthenticated: Boolean(token && user),
    isLoading,
    login,
    register,
    logout,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
