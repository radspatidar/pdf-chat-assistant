import React, { useRef, useEffect } from 'react';
import { Send, Loader2 } from 'lucide-react';

/**
 * PDF Chat Assistant — Chat Composer Component
 *
 * Multiline auto-expanding question input with:
 * - Enter-to-send (Shift+Enter for newline)
 * - 1000-character maximum guard matching backend ChatRequest @Size
 * - Character counter
 * - Loading and duplicate-submission prevention
 */
export function ChatComposer({
  query = '',
  onQueryChange,
  onSubmit,
  isLoading = false,
  disabled = false,
}) {
  const textareaRef = useRef(null);
  const MAX_CHARS = 1000;

  // Auto-resize textarea height to fit content
  useEffect(() => {
    const el = textareaRef.current;
    if (el) {
      el.style.height = 'auto';
      el.style.height = `${Math.min(el.scrollHeight, 180)}px`;
    }
  }, [query]);

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      if (query.trim() && !isLoading && !disabled) {
        onSubmit();
      }
    }
  };

  const handleChange = (e) => {
    const val = e.target.value;
    if (val.length <= MAX_CHARS) {
      onQueryChange(val);
    }
  };

  const canSubmit = Boolean(query.trim()) && !isLoading && !disabled;
  const isNearLimit = query.length >= 900;

  return (
    <div style={styles.container} data-testid="chat-composer">
      <div style={styles.inputBoxWrapper}>
        <textarea
          ref={textareaRef}
          value={query}
          onChange={handleChange}
          onKeyDown={handleKeyDown}
          placeholder="Ask a question about your documents... (Enter to send, Shift+Enter for new line)"
          disabled={isLoading || disabled}
          rows={1}
          style={{
            ...styles.textarea,
            opacity: isLoading || disabled ? 0.7 : 1,
          }}
          aria-label="Ask a question"
          data-testid="chat-textarea"
        />

        <button
          type="button"
          onClick={onSubmit}
          disabled={!canSubmit}
          style={{
            ...styles.sendButton,
            opacity: canSubmit ? 1 : 0.45,
            cursor: canSubmit ? 'pointer' : 'not-allowed',
          }}
          aria-label={isLoading ? 'Generating answer...' : 'Send question'}
          title={
            isLoading
              ? 'Generating answer...'
              : !query.trim()
              ? 'Enter a question to send'
              : 'Send question (Enter)'
          }
          data-testid="chat-submit-btn"
        >
          {isLoading ? (
            <Loader2
              size={18}
              color="#ffffff"
              style={{ animation: 'spin 1s linear infinite' }}
            />
          ) : (
            <Send size={18} color="#ffffff" />
          )}
        </button>
      </div>

      <div style={styles.footerRow}>
        <span style={styles.shortcutHint}>
          Press <kbd style={styles.kbd}>Enter</kbd> to send, <kbd style={styles.kbd}>Shift + Enter</kbd> for new line
        </span>

        <span
          style={{
            ...styles.charCounter,
            color: isNearLimit ? 'var(--color-danger)' : 'var(--color-text-muted)',
            fontWeight: isNearLimit ? 600 : 400,
          }}
          data-testid="char-counter"
        >
          {query.length} / {MAX_CHARS}
        </span>
      </div>
    </div>
  );
}

const styles = {
  container: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
    width: '100%',
  },
  inputBoxWrapper: {
    display: 'flex',
    alignItems: 'flex-end',
    gap: '8px',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-xl)',
    padding: '8px 12px',
    boxShadow: 'var(--shadow-sm)',
    transition: 'border-color var(--transition-fast)',
  },
  textarea: {
    flex: 1,
    border: 'none',
    outline: 'none',
    resize: 'none',
    backgroundColor: 'transparent',
    fontSize: 'var(--font-size-sm)',
    lineHeight: 1.5,
    color: 'var(--color-text-primary)',
    maxHeight: '180px',
    minHeight: '28px',
    padding: '4px 0',
    fontFamily: 'inherit',
  },
  sendButton: {
    width: '36px',
    height: '36px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
    border: 'none',
    transition: 'all var(--transition-fast)',
  },
  footerRow: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '0 8px',
  },
  shortcutHint: {
    fontSize: '11px',
    color: 'var(--color-text-muted)',
  },
  kbd: {
    fontSize: '10px',
    padding: '1px 4px',
    borderRadius: 'var(--radius-sm)',
    backgroundColor: 'var(--color-bg-subtle)',
    border: '1px solid var(--color-border)',
    fontFamily: 'var(--font-mono)',
  },
  charCounter: {
    fontSize: '11px',
  },
};
