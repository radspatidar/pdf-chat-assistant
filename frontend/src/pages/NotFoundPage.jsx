import React from 'react';
import { Link } from 'react-router-dom';
import { FileQuestion, ArrowLeft } from 'lucide-react';
import { Button } from '../components/ui/Button.jsx';

export function NotFoundPage() {
  return (
    <div style={styles.container}>
      <div style={styles.iconCircle}>
        <FileQuestion size={40} color="var(--color-text-muted)" />
      </div>
      <h1 style={styles.title}>404 — Page Not Found</h1>
      <p style={styles.description}>
        The page you are looking for does not exist or may have been moved.
      </p>
      <Link to="/documents">
        <Button variant="primary" size="md" icon={ArrowLeft}>
          Back to Document Library
        </Button>
      </Link>
    </div>
  );
}

const styles = {
  container: {
    minHeight: '70vh',
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    textAlign: 'center',
    padding: '32px 16px',
    gap: '16px',
  },
  iconCircle: {
    width: '64px',
    height: '64px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-bg-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: {
    fontSize: 'var(--font-size-xl)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
  },
  description: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-muted)',
    maxWidth: '360px',
  },
};
