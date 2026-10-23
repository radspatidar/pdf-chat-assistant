import React from 'react';
import { Link } from 'react-router-dom';
import { MessageSquare, ArrowLeft, ShieldCheck, Database, Cpu } from 'lucide-react';
import { Button } from '../components/ui/Button.jsx';
import { Badge } from '../components/ui/Badge.jsx';

export function ChatPlaceholderPage() {
  return (
    <div style={styles.container}>
      <div style={styles.card}>
        <div style={styles.iconCircle}>
          <MessageSquare size={36} color="var(--color-primary)" />
        </div>

        <div style={styles.badgeWrapper}>
          <Badge variant="warning" size="md">
            Phase 2 — Coming Soon
          </Badge>
        </div>

        <h1 style={styles.title}>Conversational Q&A & Semantic Chat</h1>

        <p style={styles.description}>
          The conversational RAG interface with citation tracking, reciprocal rank fusion (RRF),
          and LLM-grounded answers is scheduled for Phase 2 implementation.
        </p>

        <div style={styles.featureGrid}>
          <div style={styles.featureCard}>
            <ShieldCheck size={20} color="var(--color-success)" style={{ flexShrink: 0 }} />
            <div>
              <h4 style={styles.featureTitle}>Phase 1 Foundation Complete</h4>
              <p style={styles.featureDesc}>
                JWT authentication, PDF ingestion, Apache PDFBox parsing, and vector embedding pipelines are verified.
              </p>
            </div>
          </div>

          <div style={styles.featureCard}>
            <Database size={20} color="var(--color-primary)" style={{ flexShrink: 0 }} />
            <div>
              <h4 style={styles.featureTitle}>Document Library Ready</h4>
              <p style={styles.featureDesc}>
                Manage your PDFs in the library now. Once Phase 2 is enabled, all indexed documents will be queryable.
              </p>
            </div>
          </div>

          <div style={styles.featureCard}>
            <Cpu size={20} color="var(--color-info)" style={{ flexShrink: 0 }} />
            <div>
              <h4 style={styles.featureTitle}>Phase 2 Upcoming</h4>
              <p style={styles.featureDesc}>
                Real-time hybrid search, Ollama Llama-3.2 inference, and strict multi-tenant session persistence.
              </p>
            </div>
          </div>
        </div>

        <div style={styles.actionRow}>
          <Link to="/documents">
            <Button variant="primary" size="md" icon={ArrowLeft}>
              Return to Document Library
            </Button>
          </Link>
        </div>
      </div>
    </div>
  );
}

const styles = {
  container: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    padding: '32px 16px',
    width: '100%',
  },
  card: {
    maxWidth: '680px',
    width: '100%',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-xl)',
    padding: '40px 32px',
    boxShadow: 'var(--shadow-sm)',
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    textAlign: 'center',
    gap: '16px',
  },
  iconCircle: {
    width: '64px',
    height: '64px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: '4px',
  },
  badgeWrapper: {
    display: 'flex',
    justifyContent: 'center',
  },
  title: {
    fontSize: 'var(--font-size-xl)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
    letterSpacing: '-0.02em',
  },
  description: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-secondary)',
    lineHeight: 1.6,
    maxWidth: '520px',
  },
  featureGrid: {
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
    width: '100%',
    textAlign: 'left',
    marginTop: '12px',
  },
  featureCard: {
    display: 'flex',
    alignItems: 'flex-start',
    gap: '14px',
    padding: '14px 18px',
    backgroundColor: 'var(--color-bg-subtle)',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--color-border)',
  },
  featureTitle: {
    fontSize: 'var(--font-size-sm)',
    fontWeight: 600,
    color: 'var(--color-text-primary)',
    marginBottom: '2px',
  },
  featureDesc: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
    lineHeight: 1.4,
  },
  actionRow: {
    marginTop: '16px',
  },
};
