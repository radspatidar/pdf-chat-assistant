import React, { useState, useEffect, useRef } from 'react';
import {
  MessageSquare,
  PlusCircle,
  AlertCircle,
  FileText,
  Sparkles,
  Bot,
  Loader2,
  HelpCircle,
  RefreshCw,
} from 'lucide-react';
import { Button } from '../components/ui/Button.jsx';
import { Alert } from '../components/ui/Alert.jsx';
import { Badge } from '../components/ui/Badge.jsx';
import { ChatMessage } from '../components/chat/ChatMessage.jsx';
import { ChatComposer } from '../components/chat/ChatComposer.jsx';
import { DocumentSelector } from '../components/chat/DocumentSelector.jsx';
import { RetrievalSettings } from '../components/chat/RetrievalSettings.jsx';
import { sendChatMessage } from '../api/chat.js';
import { getDocuments } from '../api/documents.js';
import { useToast } from '../context/ToastContext.jsx';

/**
 * PDF Chat Assistant — Phase 2 Chat & RAG Page
 *
 * Full conversational interface connecting to POST /api/chat.
 * Supports:
 * - Document-grounded questions with selective or library-wide filtering
 * - Configurable retrieval topK (1-20, default 5)
 * - Grounding and retrieved-chunk indicators
 * - Multi-turn conversation sessions (persisting returned sessionId)
 * - Safe reset via "New Conversation" without deleting backend sessions
 */
export function ChatPage() {
  const toast = useToast();

  // Conversation state
  const [messages, setMessages] = useState([]);
  const [sessionId, setSessionId] = useState(null);
  const [query, setQuery] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState(null);

  // Document & Retrieval settings
  const [documents, setDocuments] = useState([]);
  const [isLoadingDocs, setIsLoadingDocs] = useState(false);
  const [selectedDocIds, setSelectedDocIds] = useState([]);
  const [topK, setTopK] = useState(5);

  const messagesEndRef = useRef(null);

  // Auto-scroll to bottom of conversation
  const scrollToBottom = () => {
    if (typeof messagesEndRef.current?.scrollIntoView === 'function') {
      messagesEndRef.current.scrollIntoView({ behavior: 'smooth' });
    }
  };

  useEffect(() => {
    scrollToBottom();
  }, [messages, isLoading]);

  // Load user's documents on mount
  const loadDocuments = async () => {
    setIsLoadingDocs(true);
    try {
      const data = await getDocuments();
      setDocuments(Array.isArray(data) ? data : []);
    } catch (err) {
      console.error('Failed to load user documents for chat scope', err);
      // Non-fatal, user can still type or retry
    } finally {
      setIsLoadingDocs(false);
    }
  };

  useEffect(() => {
    loadDocuments();
  }, []);

  // Handle Question Submission
  const handleSendMessage = async () => {
    const trimmed = query.trim();
    if (!trimmed || isLoading) return;

    setError(null);
    setIsLoading(true);

    const userMessageTime = new Date().toISOString();
    const tempUserMessage = {
      id: `user-${Date.now()}`,
      role: 'user',
      content: trimmed,
      timestamp: userMessageTime,
    };

    // Temporarily add user message to conversation
    setMessages((prev) => [...prev, tempUserMessage]);
    const submittedQuery = trimmed;
    // Clear composer
    setQuery('');

    try {
      const response = await sendChatMessage({
        query: submittedQuery,
        documentIds: selectedDocIds.length > 0 ? selectedDocIds : null,
        topK,
        sessionId,
      });

      // Update active session ID if returned by backend
      if (response.sessionId) {
        setSessionId(response.sessionId);
      }

      // Add assistant response to conversation
      const assistantMessage = {
        id: `asst-${response.assistantMessageId || Date.now()}`,
        role: 'assistant',
        content: response.answer,
        grounded: response.grounded,
        retrievedChunksCount: response.retrievedChunksCount,
        sessionId: response.sessionId,
        userMessageId: response.userMessageId,
        assistantMessageId: response.assistantMessageId,
        citations: response.citations || [],
        timestamp: new Date().toISOString(),
      };

      setMessages((prev) => [...prev, assistantMessage]);
    } catch (err) {
      console.error('Chat exchange failed:', err);

      // Restore user question into composer so user does not lose input
      setQuery(submittedQuery);

      // Rollback temporary user message from view so incomplete exchange is not shown
      setMessages((prev) => prev.filter((m) => m.id !== tempUserMessage.id));

      const errMsg =
        err?.message || 'Failed to generate answer. Please verify backend service and retry.';
      setError(errMsg);
      toast?.error?.(errMsg);
    } finally {
      setIsLoading(false);
    }
  };

  // Start a new conversation (resets local session without modifying backend data)
  const handleNewConversation = () => {
    setMessages([]);
    setSessionId(null);
    setQuery('');
    setError(null);
    toast?.info?.('Started a new conversation session.');
  };

  // Pre-fill suggested question
  const handleUsePrompt = (promptText) => {
    setQuery(promptText);
  };

  return (
    <div style={styles.pageContainer} data-testid="chat-page">
      {/* Top Conversation Header */}
      <div style={styles.topBar}>
        <div style={styles.topBarLeft}>
          <div style={styles.headerIcon}>
            <MessageSquare size={20} color="var(--color-primary)" />
          </div>
          <div>
            <h1 style={styles.headerTitle}>Document Chat & RAG Assistant</h1>
            <p style={styles.headerSubtitle}>
              Ask grounded questions across your uploaded PDF documents
            </p>
          </div>
        </div>

        <div style={styles.topBarRight}>
          {sessionId && (
            <Badge variant="info" size="sm" data-testid="session-id-badge">
              Session #{sessionId}
            </Badge>
          )}

          <Button
            variant="secondary"
            size="sm"
            icon={PlusCircle}
            onClick={handleNewConversation}
            title="Start a new conversation session"
            data-testid="new-conversation-btn"
          >
            New Conversation
          </Button>
        </div>
      </div>

      {/* RAG Controls Section (Document scope & TopK retrieval budget) */}
      <div style={styles.controlsSection}>
        <div style={styles.controlItemDoc}>
          <DocumentSelector
            documents={documents}
            selectedDocIds={selectedDocIds}
            onSelectionChange={setSelectedDocIds}
            isLoading={isLoadingDocs}
            onRefresh={loadDocuments}
          />
        </div>

        <div style={styles.controlItemSettings}>
          <RetrievalSettings
            topK={topK}
            onChange={setTopK}
            disabled={isLoading}
          />
        </div>
      </div>

      {/* Error Notice */}
      {error && (
        <div style={styles.errorBanner} data-testid="chat-error-banner">
          <Alert
            variant="error"
            title="Unable to complete request"
            message={error}
            onClose={() => setError(null)}
          />
        </div>
      )}

      {/* Scrollable Conversation Viewport */}
      <div style={styles.conversationViewport} data-testid="conversation-viewport">
        {messages.length === 0 ? (
          /* Empty State */
          <div style={styles.emptyStateContainer} data-testid="chat-empty-state">
            <div style={styles.emptyStateIconCircle}>
              <Bot size={36} color="var(--color-primary)" />
            </div>

            <h3 style={styles.emptyStateTitle}>Start a Grounded Document Conversation</h3>
            <p style={styles.emptyStateText}>
              Ask questions about your uploaded PDFs. The assistant uses hybrid vector and full-text retrieval
              (RRF) to ground answers in verifiable source passages.
            </p>

            <div style={styles.suggestionsContainer}>
              <span style={styles.suggestionsLabel}>Example questions to get started:</span>
              <div style={styles.suggestionChips}>
                <button
                  type="button"
                  style={styles.suggestionChip}
                  onClick={() => handleUsePrompt('What are the key findings and conclusions in these documents?')}
                >
                  <Sparkles size={13} color="var(--color-primary)" />
                  <span>"What are the key findings and conclusions?"</span>
                </button>

                <button
                  type="button"
                  style={styles.suggestionChip}
                  onClick={() => handleUsePrompt('Summarize the main methodology or architecture described.')}
                >
                  <Sparkles size={13} color="var(--color-primary)" />
                  <span>"Summarize the main methodology or architecture."</span>
                </button>

                <button
                  type="button"
                  style={styles.suggestionChip}
                  onClick={() => handleUsePrompt('List all critical requirements or specifications mentioned.')}
                >
                  <Sparkles size={13} color="var(--color-primary)" />
                  <span>"List all critical requirements or specifications."</span>
                </button>
              </div>
            </div>

            <div style={styles.emptyStateNote}>
              <HelpCircle size={14} color="var(--color-text-muted)" />
              <span>
                Note: Persistent conversation history browsing and session management will be integrated in Phase 4.
              </span>
            </div>
          </div>
        ) : (
          /* Rendered Message List */
          <div style={styles.messagesList} data-testid="messages-list">
            {messages.map((msg) => (
              <ChatMessage key={msg.id} message={msg} />
            ))}

            {/* In-Flight Inference Loading State */}
            {isLoading && (
              <div style={styles.loadingBubbleRow} data-testid="chat-loading-indicator">
                <div style={styles.assistantAvatarSmall}>
                  <Bot size={16} color="var(--color-primary)" />
                </div>
                <div style={styles.loadingBubble}>
                  <Loader2
                    size={16}
                    color="var(--color-primary)"
                    style={{ animation: 'spin 1s linear infinite' }}
                  />
                  <span style={styles.loadingText}>
                    Retrieving passages & synthesizing grounded answer...
                  </span>
                </div>
              </div>
            )}

            <div ref={messagesEndRef} />
          </div>
        )}
      </div>

      {/* Bottom Fixed Question Composer */}
      <div style={styles.composerSection}>
        <ChatComposer
          query={query}
          onQueryChange={setQuery}
          onSubmit={handleSendMessage}
          isLoading={isLoading}
          disabled={false}
        />
      </div>
    </div>
  );
}

const styles = {
  pageContainer: {
    display: 'flex',
    flexDirection: 'column',
    height: 'calc(100vh - 124px)',
    width: '100%',
    maxWidth: '1000px',
    margin: '0 auto',
    gap: '12px',
  },
  topBar: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingBottom: '4px',
    flexShrink: 0,
    gap: '12px',
  },
  topBarLeft: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
  },
  headerIcon: {
    width: '40px',
    height: '40px',
    borderRadius: 'var(--radius-lg)',
    backgroundColor: 'var(--color-primary-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  headerTitle: {
    fontSize: 'var(--font-size-lg)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
    lineHeight: 1.2,
  },
  headerSubtitle: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
    marginTop: '2px',
  },
  topBarRight: {
    display: 'flex',
    alignItems: 'center',
    gap: '10px',
    flexShrink: 0,
  },
  controlsSection: {
    display: 'grid',
    gridTemplateColumns: '1.4fr 1fr',
    gap: '12px',
    flexShrink: 0,
  },
  controlItemDoc: {
    minWidth: 0,
  },
  controlItemSettings: {
    minWidth: 0,
  },
  errorBanner: {
    flexShrink: 0,
  },
  conversationViewport: {
    flex: 1,
    minHeight: 0,
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-xl)',
    overflowY: 'auto',
    padding: '20px',
    boxShadow: 'var(--shadow-xs)',
    display: 'flex',
    flexDirection: 'column',
  },
  messagesList: {
    display: 'flex',
    flexDirection: 'column',
    width: '100%',
  },
  emptyStateContainer: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    textAlign: 'center',
    margin: 'auto 0',
    padding: '32px 16px',
    gap: '12px',
  },
  emptyStateIconCircle: {
    width: '64px',
    height: '64px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: '4px',
  },
  emptyStateTitle: {
    fontSize: 'var(--font-size-md)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
  },
  emptyStateText: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-secondary)',
    maxWidth: '560px',
    lineHeight: 1.5,
  },
  suggestionsContainer: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    gap: '8px',
    marginTop: '12px',
    width: '100%',
  },
  suggestionsLabel: {
    fontSize: '11px',
    fontWeight: 600,
    color: 'var(--color-text-muted)',
    textTransform: 'uppercase',
    letterSpacing: '0.04em',
  },
  suggestionChips: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
    maxWidth: '480px',
    width: '100%',
  },
  suggestionChip: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    padding: '8px 12px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-bg-subtle)',
    border: '1px solid var(--color-border)',
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-secondary)',
    cursor: 'pointer',
    textAlign: 'left',
    transition: 'all var(--transition-fast)',
  },
  emptyStateNote: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
    marginTop: '16px',
    fontSize: '11px',
    color: 'var(--color-text-muted)',
  },
  loadingBubbleRow: {
    display: 'flex',
    alignItems: 'center',
    gap: '10px',
    margin: '12px 0',
  },
  assistantAvatarSmall: {
    width: '32px',
    height: '32px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary-subtle)',
    border: '1px solid var(--color-primary-border)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  loadingBubble: {
    display: 'flex',
    alignItems: 'center',
    gap: '10px',
    padding: '10px 16px',
    backgroundColor: 'var(--color-bg-subtle)',
    borderRadius: 'var(--radius-lg)',
    border: '1px solid var(--color-border)',
  },
  loadingText: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-secondary)',
    fontWeight: 500,
  },
  composerSection: {
    flexShrink: 0,
    width: '100%',
  },
};
