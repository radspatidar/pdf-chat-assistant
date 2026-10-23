import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Routes, Route } from 'react-router-dom';
import { AuthProvider } from '../context/AuthContext.jsx';
import { ToastProvider } from '../context/ToastContext.jsx';
import { LoginPage } from '../pages/LoginPage.jsx';
import { RegisterPage } from '../pages/RegisterPage.jsx';
import * as authApi from '../api/auth.js';
import { ApiError } from '../api/client.js';

function renderWithProviders(ui, initialRoute = '/') {
  return render(
    <MemoryRouter initialEntries={[initialRoute]}>
      <AuthProvider>
        <ToastProvider>{ui}</ToastProvider>
      </AuthProvider>
    </MemoryRouter>
  );
}

describe('Authentication Pages & Flows', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('validates required fields and email format on login form', async () => {
    const user = userEvent.setup();
    renderWithProviders(<LoginPage />, '/login');

    const submitBtn = screen.getByRole('button', { name: /sign in/i });
    await user.click(submitBtn);

    expect(await screen.findByText(/email address is required/i)).toBeInTheDocument();
    expect(screen.getByText(/password is required/i)).toBeInTheDocument();

    // Type invalid email
    const emailInput = screen.getByLabelText(/email address/i);
    await user.type(emailInput, 'not-an-email');
    await user.click(submitBtn);

    expect(await screen.findByText(/please enter a valid email address/i)).toBeInTheDocument();
  });

  it('handles successful login and stores JWT token and user profile', async () => {
    const user = userEvent.setup();
    const mockAuthResponse = {
      token: 'mock-jwt-token-12345',
      tokenType: 'Bearer',
      userId: 42,
      email: 'user@example.com',
      name: 'Alice Developer',
      role: 'USER',
    };

    vi.spyOn(authApi, 'loginUser').mockResolvedValueOnce(mockAuthResponse);

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/documents" element={<div>Document Library Destination</div>} />
      </Routes>,
      '/login'
    );

    await user.type(screen.getByLabelText(/email address/i), 'user@example.com');
    await user.type(screen.getByLabelText(/password/i), 'Password123!');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    await waitFor(() => {
      expect(authApi.loginUser).toHaveBeenCalledWith({
        email: 'user@example.com',
        password: 'Password123!',
      });
      expect(localStorage.getItem('pdfchat_token')).toBe('mock-jwt-token-12345');
      expect(screen.getByText('Document Library Destination')).toBeInTheDocument();
    });
  });

  it('displays backend error message on failed login', async () => {
    const user = userEvent.setup();
    vi.spyOn(authApi, 'loginUser').mockRejectedValueOnce(
      new ApiError('Invalid email or password', 403, 'FORBIDDEN')
    );

    renderWithProviders(<LoginPage />, '/login');

    await user.type(screen.getByLabelText(/email address/i), 'wrong@example.com');
    await user.type(screen.getByLabelText(/password/i), 'WrongPass');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(await screen.findByText('Invalid email or password')).toBeInTheDocument();
    expect(localStorage.getItem('pdfchat_token')).toBeNull();
  });

  it('validates registration form rules (name length, email, password min length, match)', async () => {
    const user = userEvent.setup();
    renderWithProviders(<RegisterPage />, '/register');

    const submitBtn = screen.getByRole('button', { name: /create account/i });
    await user.click(submitBtn);

    expect(await screen.findByText(/full name is required/i)).toBeInTheDocument();
    expect(screen.getByText(/email address is required/i)).toBeInTheDocument();
    expect(screen.getByText(/password is required/i)).toBeInTheDocument();

    // Type short password and mismatching confirm password
    await user.type(screen.getByLabelText(/full name/i), 'Bob Smith');
    await user.type(screen.getByLabelText(/email address/i), 'bob@example.com');
    await user.type(screen.getByLabelText(/^password/i), '123');
    await user.type(screen.getByLabelText(/confirm password/i), '123456');
    await user.click(submitBtn);

    expect(await screen.findByText(/password must be at least 6 characters long/i)).toBeInTheDocument();
    expect(screen.getByText(/passwords do not match/i)).toBeInTheDocument();
  });

  it('handles successful registration and redirects to documents', async () => {
    const user = userEvent.setup();
    const mockAuthResponse = {
      token: 'jwt-registered-token-777',
      tokenType: 'Bearer',
      userId: 99,
      email: 'newuser@example.com',
      name: 'New User',
      role: 'USER',
    };

    vi.spyOn(authApi, 'registerUser').mockResolvedValueOnce(mockAuthResponse);

    renderWithProviders(
      <Routes>
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/documents" element={<div>Registered Dashboard</div>} />
      </Routes>,
      '/register'
    );

    await user.type(screen.getByLabelText(/full name/i), 'New User');
    await user.type(screen.getByLabelText(/email address/i), 'newuser@example.com');
    await user.type(screen.getByLabelText(/^password/i), 'SecurePass123!');
    await user.type(screen.getByLabelText(/confirm password/i), 'SecurePass123!');
    await user.click(screen.getByRole('button', { name: /create account/i }));

    await waitFor(() => {
      expect(authApi.registerUser).toHaveBeenCalledWith({
        name: 'New User',
        email: 'newuser@example.com',
        password: 'SecurePass123!',
      });
      expect(localStorage.getItem('pdfchat_token')).toBe('jwt-registered-token-777');
      expect(screen.getByText('Registered Dashboard')).toBeInTheDocument();
    });
  });
});
