import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Routes, Route } from 'react-router-dom';
import { AuthProvider } from '../context/AuthContext.jsx';
import { ToastProvider } from '../context/ToastContext.jsx';
import { ProtectedRoute } from '../routes/ProtectedRoute.jsx';
import { AppLayout } from '../layouts/AppLayout.jsx';

function renderProtectedRoute(initialRoute = '/documents', preloadedAuth = null) {
  if (preloadedAuth) {
    localStorage.setItem('pdfchat_token', preloadedAuth.token);
    localStorage.setItem('pdfchat_user', JSON.stringify(preloadedAuth.user));
  }

  return render(
    <MemoryRouter initialEntries={[initialRoute]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/login" element={<div>Login Page Screen</div>} />
            <Route element={<ProtectedRoute />}>
              <Route element={<AppLayout />}>
                <Route path="/documents" element={<div>Protected Document Library Content</div>} />
                <Route path="/chat" element={<div>Phase 2 Chat Screen</div>} />
              </Route>
            </Route>
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>
  );
}

describe('Protected Route & Application Shell', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('redirects unauthenticated user to login screen when accessing protected route', () => {
    renderProtectedRoute('/documents');
    expect(screen.getByText('Login Page Screen')).toBeInTheDocument();
    expect(screen.queryByText('Protected Document Library Content')).not.toBeInTheDocument();
  });

  it('allows access to protected content when valid token and user profile exist', () => {
    const mockAuth = {
      token: 'valid-jwt',
      user: { userId: 1, name: 'John Doe', email: 'john@example.com', role: 'USER' },
    };

    renderProtectedRoute('/documents', mockAuth);

    expect(screen.getByText('Protected Document Library Content')).toBeInTheDocument();
    expect(screen.getByText('PDF Chat Assistant')).toBeInTheDocument();
    expect(screen.getByText('John Doe')).toBeInTheDocument();
    expect(screen.getByText('john@example.com')).toBeInTheDocument();
  });

  it('clears session and redirects to /login when user clicks Sign Out', async () => {
    const user = userEvent.setup();
    const mockAuth = {
      token: 'valid-jwt',
      user: { userId: 1, name: 'John Doe', email: 'john@example.com', role: 'USER' },
    };

    renderProtectedRoute('/documents', mockAuth);

    const signOutBtn = screen.getByRole('button', { name: /sign out/i });
    await user.click(signOutBtn);

    expect(screen.getByText('Login Page Screen')).toBeInTheDocument();
    expect(localStorage.getItem('pdfchat_token')).toBeNull();
    expect(localStorage.getItem('pdfchat_user')).toBeNull();
  });

  it('shows Phase 2 badge on Chat navigation link', () => {
    const mockAuth = {
      token: 'valid-jwt',
      user: { userId: 1, name: 'John Doe', email: 'john@example.com', role: 'USER' },
    };

    renderProtectedRoute('/documents', mockAuth);
    expect(screen.getByText(/phase 2/i)).toBeInTheDocument();
  });
});
