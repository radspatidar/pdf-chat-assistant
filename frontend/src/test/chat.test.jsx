import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ChatPage } from '../pages/ChatPage.jsx';
import { ToastProvider } from '../context/ToastContext.jsx';
import * as chatApi from '../api/chat.js';
import * as docApi from '../api/documents.js';
import App from '../App.jsx';

function renderChatPage() {
  return render(
    <MemoryRouter initialEntries={['/chat']}>
      <ToastProvider>
        <ChatPage />
      </ToastProvider>
    </MemoryRouter>
  );
}

describe('Phase 2 — PDF Chat & RAG Integration', () => {
  const mockDocuments = [
    {
      id: 101,
      originalFilename: 'architecture_guide.pdf',
      status: 'COMPLETED',
      chunkCount: 24,
      fileSize: 1024000,
      createdAt: '2026-10-23T10:00:00',
    },
    {
      id: 102,
      originalFilename: 'financial_q3.pdf',
      status: 'COMPLETED',
      chunkCount: 40,
      fileSize: 2048000,
      createdAt: '2026-10-23T11:00:00',
    },
    {
      id: 103,
      originalFilename: 'processing_manual.pdf',
      status: 'PROCESSING',
      chunkCount: null,
      fileSize: 512000,
      createdAt: '2026-10-23T12:00:00',
    },
    {
      id: 104,
      originalFilename: 'corrupt_report.pdf',
      status: 'FAILED',
      chunkCount: null,
      fileSize: 128000,
      errorMessage: 'Invalid PDF syntax',
      createdAt: '2026-10-23T12:30:00',
    },
  ];

  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(docApi, 'getDocuments').mockResolvedValue(mockDocuments);
  });

  // 1. Chat placeholder is replaced with real chat interface
  it('1. replaces placeholder and renders the functional chat interface', async () => {
    renderChatPage();

    expect(screen.getByText(/Document Chat & RAG Assistant/i)).toBeInTheDocument();
    expect(screen.getByTestId('chat-empty-state')).toBeInTheDocument();
    expect(screen.getByTestId('chat-composer')).toBeInTheDocument();
    expect(screen.getByTestId('document-selector')).toBeInTheDocument();
    expect(screen.getByTestId('retrieval-settings')).toBeInTheDocument();
  });

  // 2. Empty question cannot be submitted
  it('2. prevents empty or whitespace-only submission and keeps send button disabled', async () => {
    const user = userEvent.setup();
    const chatSpy = vi.spyOn(chatApi, 'sendChatMessage');

    renderChatPage();

    const submitBtn = screen.getByTestId('chat-submit-btn');
    const textarea = screen.getByTestId('chat-textarea');

    expect(submitBtn).toBeDisabled();

    // Type spaces
    await user.type(textarea, '   ');
    expect(submitBtn).toBeDisabled();

    // Press Enter
    await user.keyboard('{Enter}');
    expect(chatSpy).not.toHaveBeenCalled();
  });

  // 3. Eligible documents can be selected
  it('3. allows selecting eligible (COMPLETED) documents', async () => {
    const user = userEvent.setup();
    renderChatPage();

    // Open picker panel
    const toggleBtn = screen.getByTestId('toggle-doc-selector-btn');
    await user.click(toggleBtn);

    const docRow101 = screen.getByTestId('doc-row-101');
    const checkbox101 = within(docRow101).getByRole('checkbox');
    expect(checkbox101).not.toBeDisabled();

    await user.click(checkbox101);
    expect(checkbox101).toBeChecked();

    // Verify scope label updates
    expect(screen.getByTestId('document-scope-label')).toHaveTextContent('1 of 2 selected');
  });

  // 4. Ineligible documents are handled correctly
  it('4. disables selection for ineligible PROCESSING and FAILED documents with clear status badges', async () => {
    const user = userEvent.setup();
    renderChatPage();

    const toggleBtn = screen.getByTestId('toggle-doc-selector-btn');
    await user.click(toggleBtn);

    // Processing document 103
    const docRow103 = screen.getByTestId('doc-row-103');
    const checkbox103 = within(docRow103).getByRole('checkbox');
    expect(checkbox103).toBeDisabled();
    expect(within(docRow103).getByText('Processing')).toBeInTheDocument();

    // Failed document 104
    const docRow104 = screen.getByTestId('doc-row-104');
    const checkbox104 = within(docRow104).getByRole('checkbox');
    expect(checkbox104).toBeDisabled();
    expect(within(docRow104).getByText('Failed')).toBeInTheDocument();
  });

  // 5. topK defaults to 5
  it('5. defaults topK retrieval budget to 5', async () => {
    renderChatPage();
    const topkBadge = screen.getByTestId('topk-value-badge');
    expect(topkBadge).toHaveTextContent('5 passages');
  });

  // 6. Chosen topK value is updated and clamped 1-20
  it('6. adjusts topK setting via increment and decrement buttons within 1 to 20 range', async () => {
    const user = userEvent.setup();
    renderChatPage();

    const incBtn = screen.getByTestId('topk-increment-btn');
    const decBtn = screen.getByTestId('topk-decrement-btn');

    await user.click(incBtn);
    expect(screen.getByTestId('topk-value-badge')).toHaveTextContent('6 passages');

    await user.click(decBtn);
    await user.click(decBtn);
    expect(screen.getByTestId('topk-value-badge')).toHaveTextContent('4 passages');
  });

  // 7. Correct request payload sent to POST /api/chat
  it('7. sends the correct ChatRequest payload with query, selected docIds, and topK', async () => {
    const user = userEvent.setup();
    const chatSpy = vi.spyOn(chatApi, 'sendChatMessage').mockResolvedValueOnce({
      query: 'What is the system architecture?',
      answer: 'The system uses Spring Boot, pgvector, and Ollama.',
      grounded: true,
      retrievedChunksCount: 5,
      sessionId: 42,
      userMessageId: 1001,
      assistantMessageId: 1002,
      citations: [],
    });

    renderChatPage();

    // Select document 101
    await user.click(screen.getByTestId('toggle-doc-selector-btn'));
    const checkbox101 = within(screen.getByTestId('doc-row-101')).getByRole('checkbox');
    await user.click(checkbox101);

    // Type query
    const textarea = screen.getByTestId('chat-textarea');
    await user.type(textarea, 'What is the system architecture?');

    // Submit
    await user.click(screen.getByTestId('chat-submit-btn'));

    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledWith({
        query: 'What is the system architecture?',
        documentIds: [101],
        topK: 5,
        sessionId: null,
      });
    });
  });

  // 8. First response stores returned sessionId
  it('8. stores the returned sessionId from first response and displays session badge', async () => {
    const user = userEvent.setup();
    vi.spyOn(chatApi, 'sendChatMessage').mockResolvedValueOnce({
      query: 'First question',
      answer: 'First answer',
      grounded: true,
      retrievedChunksCount: 3,
      sessionId: 99,
      userMessageId: 201,
      assistantMessageId: 202,
    });

    renderChatPage();

    const textarea = screen.getByTestId('chat-textarea');
    await user.type(textarea, 'First question');
    await user.click(screen.getByTestId('chat-submit-btn'));

    await waitFor(() => {
      expect(screen.getByTestId('session-id-badge')).toHaveTextContent('Session #99');
    });
  });

  // 9. Follow-up requests reuse that sessionId
  it('9. reuses active sessionId for follow-up questions in the same session', async () => {
    const user = userEvent.setup();
    const chatSpy = vi
      .spyOn(chatApi, 'sendChatMessage')
      .mockResolvedValueOnce({
        query: 'First question',
        answer: 'First answer',
        grounded: true,
        retrievedChunksCount: 2,
        sessionId: 88,
        userMessageId: 301,
        assistantMessageId: 302,
      })
      .mockResolvedValueOnce({
        query: 'Follow-up question',
        answer: 'Follow-up answer',
        grounded: true,
        retrievedChunksCount: 2,
        sessionId: 88,
        userMessageId: 303,
        assistantMessageId: 304,
      });

    renderChatPage();

    const textarea = screen.getByTestId('chat-textarea');

    // Turn 1
    await user.type(textarea, 'First question');
    await user.click(screen.getByTestId('chat-submit-btn'));

    await waitFor(() => {
      expect(screen.getByText('First answer')).toBeInTheDocument();
    });

    // Turn 2 (Follow-up)
    await user.type(textarea, 'Follow-up question');
    await user.click(screen.getByTestId('chat-submit-btn'));

    await waitFor(() => {
      expect(chatSpy).toHaveBeenLastCalledWith({
        query: 'Follow-up question',
        documentIds: null,
        topK: 5,
        sessionId: 88,
      });
      expect(screen.getByText('Follow-up answer')).toBeInTheDocument();
    });
  });

  // 10. Actual assistant answer is rendered
  it('10. renders the actual assistant answer returned by backend without fabrication', async () => {
    const user = userEvent.setup();
    vi.spyOn(chatApi, 'sendChatMessage').mockResolvedValueOnce({
      query: 'Summarize the document',
      answer: 'This document describes high-concurrency PDF ingestion using Spring Boot.',
      grounded: true,
      retrievedChunksCount: 4,
      sessionId: 55,
      userMessageId: 401,
      assistantMessageId: 402,
    });

    renderChatPage();

    await user.type(screen.getByTestId('chat-textarea'), 'Summarize the document');
    await user.click(screen.getByTestId('chat-submit-btn'));

    expect(
      await screen.findByText(
        'This document describes high-concurrency PDF ingestion using Spring Boot.'
      )
    ).toBeInTheDocument();
  });

  // 11. Grounding status and chunk count are shown only when returned
  it('11. renders grounding status badge and retrieved chunk count pill based on real ChatResponse', async () => {
    const user = userEvent.setup();
    vi.spyOn(chatApi, 'sendChatMessage').mockResolvedValueOnce({
      query: 'Is this grounded?',
      answer: 'Yes, grounded answer.',
      grounded: true,
      retrievedChunksCount: 5,
      sessionId: 12,
      userMessageId: 501,
      assistantMessageId: 502,
    });

    renderChatPage();

    await user.type(screen.getByTestId('chat-textarea'), 'Is this grounded?');
    await user.click(screen.getByTestId('chat-submit-btn'));

    expect(await screen.findByTestId('grounding-badge')).toHaveTextContent(
      'Grounded in Sources'
    );
    expect(screen.getByTestId('retrieved-chunks-badge')).toHaveTextContent('5 chunks retrieved');
  });

  // 12. Loading and duplicate-submission behavior
  it('12. shows loading indicator during inference and prevents duplicate submissions', async () => {
    const user = userEvent.setup();
    let resolveInference;
    const inferencePromise = new Promise((resolve) => {
      resolveInference = resolve;
    });

    vi.spyOn(chatApi, 'sendChatMessage').mockReturnValue(inferencePromise);

    renderChatPage();

    const textarea = screen.getByTestId('chat-textarea');
    await user.type(textarea, 'Slow question');

    const submitBtn = screen.getByTestId('chat-submit-btn');
    await user.click(submitBtn);

    // Loading indicator appears
    expect(screen.getByTestId('chat-loading-indicator')).toBeInTheDocument();
    expect(submitBtn).toBeDisabled();

    // Resolve promise
    resolveInference({
      query: 'Slow question',
      answer: 'Done answer',
      grounded: true,
      retrievedChunksCount: 1,
      sessionId: 77,
      userMessageId: 601,
      assistantMessageId: 602,
    });

    await waitFor(() => {
      expect(screen.queryByTestId('chat-loading-indicator')).not.toBeInTheDocument();
      expect(screen.getByText('Done answer')).toBeInTheDocument();
    });
  });

  // 13. Network and backend errors are displayed safely and user question preserved
  it('13. displays error banner on failure and preserves user question in composer for retry', async () => {
    const user = userEvent.setup();
    vi.spyOn(chatApi, 'sendChatMessage').mockRejectedValueOnce(
      new Error('Ollama inference service is currently overloaded')
    );

    renderChatPage();

    const textarea = screen.getByTestId('chat-textarea');
    await user.type(textarea, 'Crucial question to retry');
    await user.click(screen.getByTestId('chat-submit-btn'));

    await waitFor(() => {
      expect(screen.getByTestId('chat-error-banner')).toBeInTheDocument();
      expect(
        screen.getByText(/Ollama inference service is currently overloaded/i)
      ).toBeInTheDocument();
    });

    // The user's query is restored in the textarea for retry
    expect(textarea).toHaveValue('Crucial question to retry');
  });

  // 14. Starting a new conversation resets local state without deleting backend data
  it('14. resets conversation state and active sessionId when clicking New Conversation', async () => {
    const user = userEvent.setup();
    vi.spyOn(chatApi, 'sendChatMessage').mockResolvedValueOnce({
      query: 'Hello',
      answer: 'Hello response',
      grounded: true,
      retrievedChunksCount: 1,
      sessionId: 123,
      userMessageId: 701,
      assistantMessageId: 702,
    });

    renderChatPage();

    await user.type(screen.getByTestId('chat-textarea'), 'Hello');
    await user.click(screen.getByTestId('chat-submit-btn'));

    await waitFor(() => {
      expect(screen.getByText('Hello response')).toBeInTheDocument();
      expect(screen.getByTestId('session-id-badge')).toHaveTextContent('Session #123');
    });

    // Click "New Conversation"
    await user.click(screen.getByTestId('new-conversation-btn'));

    // Returns to empty state and clears session badge
    expect(screen.getByTestId('chat-empty-state')).toBeInTheDocument();
    expect(screen.queryByTestId('session-id-badge')).not.toBeInTheDocument();
    expect(screen.queryByText('Hello response')).not.toBeInTheDocument();
  });
});
