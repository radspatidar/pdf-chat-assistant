import React from 'react';
import { Sliders, Minus, Plus, HelpCircle } from 'lucide-react';

/**
 * PDF Chat Assistant — Retrieval Settings (TopK) Component
 *
 * Provides a user-friendly control to adjust RAG retrieval chunk budget.
 * Clamped strictly between 1 and 20 (default 5).
 */
export function RetrievalSettings({ topK = 5, onChange, disabled = false }) {
  const handleSliderChange = (e) => {
    const val = parseInt(e.target.value, 10);
    if (!isNaN(val)) {
      onChange(Math.min(20, Math.max(1, val)));
    }
  };

  const handleDecrement = () => {
    if (topK > 1 && !disabled) {
      onChange(topK - 1);
    }
  };

  const handleIncrement = () => {
    if (topK < 20 && !disabled) {
      onChange(topK + 1);
    }
  };

  return (
    <div style={styles.container} data-testid="retrieval-settings">
      <div style={styles.header}>
        <div style={styles.headerLeft}>
          <Sliders size={15} color="var(--color-primary)" />
          <span style={styles.title}>Retrieval Context Budget (topK):</span>
          <span style={styles.valueBadge} data-testid="topk-value-badge">
            {topK} {topK === 1 ? 'passage' : 'passages'}
          </span>
        </div>

        <div style={styles.helpIconWrapper} title="Controls how many relevant document passages are retrieved from PostgreSQL vector storage to ground the answer (range: 1–20, default: 5).">
          <HelpCircle size={14} color="var(--color-text-muted)" />
        </div>
      </div>

      <div style={styles.controlRow}>
        <button
          type="button"
          onClick={handleDecrement}
          disabled={disabled || topK <= 1}
          style={styles.stepButton}
          aria-label="Decrease retrieval passages"
          data-testid="topk-decrement-btn"
        >
          <Minus size={14} />
        </button>

        <input
          type="range"
          min="1"
          max="20"
          step="1"
          value={topK}
          onChange={handleSliderChange}
          disabled={disabled}
          style={styles.slider}
          aria-label="Retrieval topK slider"
          data-testid="topk-slider"
        />

        <button
          type="button"
          onClick={handleIncrement}
          disabled={disabled || topK >= 20}
          style={styles.stepButton}
          aria-label="Increase retrieval passages"
          data-testid="topk-increment-btn"
        >
          <Plus size={14} />
        </button>
      </div>

      <p style={styles.caption}>
        Higher values retrieve more context for broader answers; lower values focus strictly on top-ranked passages.
      </p>
    </div>
  );
}

const styles = {
  container: {
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-lg)',
    padding: '10px 16px',
    boxShadow: 'var(--shadow-xs)',
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
  },
  header: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  headerLeft: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
  },
  title: {
    fontSize: 'var(--font-size-xs)',
    fontWeight: 600,
    color: 'var(--color-text-secondary)',
  },
  valueBadge: {
    fontSize: '11px',
    fontWeight: 600,
    backgroundColor: 'var(--color-info-bg)',
    color: 'var(--color-info)',
    padding: '2px 8px',
    borderRadius: 'var(--radius-full)',
    border: '1px solid var(--color-info-border)',
  },
  helpIconWrapper: {
    cursor: 'help',
    display: 'flex',
    alignItems: 'center',
  },
  controlRow: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
  },
  slider: {
    flex: 1,
    height: '6px',
    borderRadius: 'var(--radius-full)',
    accentColor: 'var(--color-primary)',
    cursor: 'pointer',
  },
  stepButton: {
    width: '26px',
    height: '26px',
    borderRadius: 'var(--radius-sm)',
    border: '1px solid var(--color-border)',
    backgroundColor: 'var(--color-bg-subtle)',
    color: 'var(--color-text-secondary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    cursor: 'pointer',
    transition: 'all var(--transition-fast)',
  },
  caption: {
    margin: 0,
    fontSize: '11px',
    color: 'var(--color-text-muted)',
    lineHeight: 1.4,
  },
};
