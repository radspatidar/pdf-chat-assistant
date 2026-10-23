import React from 'react';
import { User, Bot, CheckCircle2, AlertCircle, Layers } from 'lucide-react';
import { Badge } from '../ui/Badge.jsx';
import { SafeMarkdown } from './SafeMarkdown.jsx';

/**
 * PDF Chat Assistant — Chat Message Component
 *
 * Renders individual user and assistant chat bubbles.
 * Displays grounding status badges and retrieved chunk count pills
 * strictly derived from real ChatResponse values.
 */
export function ChatMessage({ message }) {
  const isUser = message.role === 'user';

  const formatTime = (ts) => {
    if (!ts) return '';
    try {
      const date = new Date(ts);
      return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    } catch {
      return '';
    }
  };

  return (
    <div
      style={{
        ...styles.messageRow,
        justifyContent: isUser ? 'flex-end' : 'flex-start',
      }}
      data-testid={`chat-message-${message.role}`}
    >
      {!isUser && (
        <div style={styles.assistantAvatar} aria-label="AI Assistant">
          <Bot size={18} color="var(--color-primary)" />
        </div>
      )}

      <div
        style={{
          ...styles.messageBubble,
          ...(isUser ? styles.userBubble : styles.assistantBubble),
        }}
      >
        {/* Message Header (Role and Timestamp) */}
        <div style={styles.messageMeta}>
          <span style={styles.senderLabel}>
            {isUser ? 'You' : 'Assistant'}
          </span>
          {message.timestamp && (
            <span style={styles.timestamp}>{formatTime(message.timestamp)}</span>
          )}
        </div>

        {/* Message Body */}
        <div style={styles.messageBody}>
          {isUser ? (
            <div style={styles.userText}>{message.content}</div>
          ) : (
            <>
              {message.content ? (
                <SafeMarkdown content={message.content} />
              ) : (
                <span style={styles.emptyNotice}>No answer generated.</span>
              )}
            </>
          )}
        </div>

        {/* Grounding and retrieval indicators (assistant messages only) */}
        {!isUser && (
          <div style={styles.indicatorsRow}>
            {typeof message.grounded === 'boolean' && (
              <Badge
                variant={message.grounded ? 'success' : 'warning'}
                size="sm"
                icon={message.grounded ? CheckCircle2 : AlertCircle}
                data-testid="grounding-badge"
              >
                {message.grounded ? 'Grounded in Sources' : 'Not Grounded / Insufficient Context'}
              </Badge>
            )}

            {typeof message.retrievedChunksCount === 'number' && (
              <Badge
                variant="info"
                size="sm"
                icon={Layers}
                data-testid="retrieved-chunks-badge"
              >
                {message.retrievedChunksCount} {message.retrievedChunksCount === 1 ? 'chunk' : 'chunks'} retrieved
              </Badge>
            )}
          </div>
        )}
      </div>

      {isUser && (
        <div style={styles.userAvatar} aria-label="User">
          <User size={18} color="#ffffff" />
        </div>
      )}
    </div>
  );
}

const styles = {
  messageRow: {
    display: 'flex',
    gap: '12px',
    margin: '12px 0',
    width: '100%',
    alignItems: 'flex-start',
  },
  assistantAvatar: {
    width: '36px',
    height: '36px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary-subtle)',
    border: '1px solid var(--color-primary-border)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
    marginTop: '2px',
  },
  userAvatar: {
    width: '36px',
    height: '36px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
    marginTop: '2px',
  },
  messageBubble: {
    maxWidth: '75%',
    minWidth: '180px',
    borderRadius: 'var(--radius-lg)',
    padding: '14px 18px',
    boxShadow: 'var(--shadow-xs)',
    display: 'flex',
    flexDirection: 'column',
    gap: '8px',
  },
  userBubble: {
    backgroundColor: 'var(--color-primary)',
    color: 'var(--color-text-inverted)',
    borderBottomRightRadius: 'var(--radius-sm)',
  },
  assistantBubble: {
    backgroundColor: 'var(--color-bg-surface)',
    color: 'var(--color-text-primary)',
    border: '1px solid var(--color-border)',
    borderBottomLeftRadius: 'var(--radius-sm)',
  },
  messageMeta: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: '8px',
    borderBottom: '1px solid rgba(0, 0, 0, 0.05)',
    paddingBottom: '4px',
    fontSize: '11px',
  },
  senderLabel: {
    fontWeight: 600,
    opacity: 0.9,
  },
  timestamp: {
    opacity: 0.75,
  },
  messageBody: {
    fontSize: 'var(--font-size-sm)',
    lineHeight: 1.6,
  },
  userText: {
    whiteSpace: 'pre-wrap',
    wordBreak: 'break-word',
  },
  emptyNotice: {
    color: 'var(--color-text-muted)',
    fontStyle: 'italic',
  },
  indicatorsRow: {
    display: 'flex',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: '8px',
    marginTop: '6px',
    paddingTop: '8px',
    borderTop: '1px solid var(--color-border)',
  },
};
