import React from 'react';
import { Outlet, Navigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import { FileText } from 'lucide-react';

export function AuthLayout() {
  const { isAuthenticated } = useAuth();

  // If already authenticated, redirect to Document Library
  if (isAuthenticated) {
    return <Navigate to="/documents" replace />;
  }

  return (
    <div style={styles.container}>
      <div style={styles.cardWrapper}>
        <div style={styles.brandingHeader}>
          <div style={styles.logoIcon}>
            <FileText size={24} color="#ffffff" />
          </div>
          <h1 style={styles.brandTitle}>PDF Chat Assistant</h1>
          <p style={styles.brandSubtitle}>
            AI-powered document intelligence and semantic question answering
          </p>
        </div>

        <div style={styles.authCard}>
          <Outlet />
        </div>

        <footer style={styles.footer}>
          <span>PDF Chat Assistant &copy; {new Date().getFullYear()} &middot; Production SaaS Platform</span>
        </footer>
      </div>
    </div>
  );
}

const styles = {
  container: {
    minHeight: '100vh',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'var(--color-bg-app)',
    padding: '32px 16px',
  },
  cardWrapper: {
    width: '100%',
    maxWidth: '440px',
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    gap: '24px',
  },
  brandingHeader: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    textAlign: 'center',
    gap: '8px',
  },
  logoIcon: {
    width: '48px',
    height: '48px',
    borderRadius: 'var(--radius-lg)',
    backgroundColor: 'var(--color-primary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    boxShadow: 'var(--shadow-md)',
    marginBottom: '4px',
  },
  brandTitle: {
    fontSize: 'var(--font-size-xl)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
    letterSpacing: '-0.02em',
  },
  brandSubtitle: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-muted)',
    maxWidth: '320px',
    lineHeight: 1.4,
  },
  authCard: {
    width: '100%',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-xl)',
    boxShadow: 'var(--shadow-md)',
    padding: '32px',
  },
  footer: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
    textAlign: 'center',
  },
};
