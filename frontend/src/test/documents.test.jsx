import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { DocumentList } from '../components/documents/DocumentList.jsx';
import { DocumentsPage } from '../pages/DocumentsPage.jsx';
import { ToastProvider } from '../context/ToastContext.jsx';
import * as docApi from '../api/documents.js';

function renderWithToast(ui) {
  return render(<ToastProvider>{ui}</ToastProvider>);
}

describe('Document Library & Processing Status', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  const mockDocuments = [
    {
      id: 1,
      originalFilename: 'spring_boot_reference.pdf',
      pageCount: 14,
      status: 'COMPLETED',
      fileSize: 2097152,
      chunkCount: 52,
      createdAt: '2026-10-22T10:00:00',
    },
    {
      id: 2,
      originalFilename: 'database_design.pdf',
      pageCount: null,
      status: 'PROCESSING',
      fileSize: 1048576,
      chunkCount: null,
      createdAt: '2026-10-22T11:00:00',
    },
    {
      id: 3,
      originalFilename: 'corrupt_scan.pdf',
      pageCount: null,
      status: 'FAILED',
      fileSize: 524288,
      chunkCount: null,
      errorMessage: 'Malformed or corrupted PDF file: Missing EOF marker',
      createdAt: '2026-10-22T12:00:00',
    },
  ];

  it('renders empty state when library has no documents', () => {
    renderWithToast(
      <DocumentList
        documents={[]}
        isLoading={false}
        onRefresh={vi.fn()}
        onRetry={vi.fn()}
      />
    );

    expect(screen.getByText(/no documents in your library yet/i)).toBeInTheDocument();
  });

  it('renders document items with metadata and status badges', () => {
    renderWithToast(
      <DocumentList
        documents={mockDocuments}
        isLoading={false}
        onRefresh={vi.fn()}
        onRetry={vi.fn()}
      />
    );

    // Document 1 - COMPLETED
    expect(screen.getByText('spring_boot_reference.pdf')).toBeInTheDocument();
    expect(screen.getByText('Ready')).toBeInTheDocument();
    expect(screen.getByText(/14 pages/i)).toBeInTheDocument();
    expect(screen.getByText(/52 chunks/i)).toBeInTheDocument();

    // Document 2 - PROCESSING
    expect(screen.getByText('database_design.pdf')).toBeInTheDocument();
    expect(screen.getByText('Processing')).toBeInTheDocument();

    // Document 3 - FAILED
    expect(screen.getByText('corrupt_scan.pdf')).toBeInTheDocument();
    expect(screen.getByText('Failed')).toBeInTheDocument();
    expect(
      screen.getByText(/Malformed or corrupted PDF file: Missing EOF marker/i)
    ).toBeInTheDocument();

    // Retry button visible ONLY for FAILED document
    const retryButtons = screen.getAllByRole('button', { name: /retry/i });
    expect(retryButtons).toHaveLength(1);
  });

  it('filters documents when searching by filename', async () => {
    const user = userEvent.setup();
    renderWithToast(
      <DocumentList
        documents={mockDocuments}
        isLoading={false}
        onRefresh={vi.fn()}
        onRetry={vi.fn()}
      />
    );

    const searchInput = screen.getByPlaceholderText(/search documents by filename/i);
    await user.type(searchInput, 'spring');

    expect(screen.getByText('spring_boot_reference.pdf')).toBeInTheDocument();
    expect(screen.queryByText('database_design.pdf')).not.toBeInTheDocument();
    expect(screen.queryByText('corrupt_scan.pdf')).not.toBeInTheDocument();
  });

  it('invokes retry callback when clicking retry on a failed document', async () => {
    const user = userEvent.setup();
    const handleRetry = vi.fn().mockResolvedValueOnce({});

    renderWithToast(
      <DocumentList
        documents={mockDocuments}
        isLoading={false}
        onRefresh={vi.fn()}
        onRetry={handleRetry}
      />
    );

    const retryBtn = screen.getByRole('button', { name: /retry/i });
    await user.click(retryBtn);

    expect(handleRetry).toHaveBeenCalledWith(3);
  });

  it('polls active PROCESSING documents and updates status to COMPLETED upon terminal transition', async () => {
    // Initial fetch returns 1 processing document
    vi.spyOn(docApi, 'getDocuments').mockResolvedValueOnce([
      {
        id: 10,
        originalFilename: 'in_progress.pdf',
        status: 'PROCESSING',
        fileSize: 1000000,
        createdAt: new Date().toISOString(),
      },
    ]);

    // Polling status returns COMPLETED on the next poll
    vi.spyOn(docApi, 'getDocumentStatus').mockResolvedValueOnce({
      id: 10,
      originalFilename: 'in_progress.pdf',
      status: 'COMPLETED',
      pageCount: 5,
      chunkCount: 20,
      fileSize: 1000000,
      createdAt: new Date().toISOString(),
    });

    renderWithToast(<DocumentsPage pollIntervalMs={100} />);

    // Initial load displays processing state
    expect(await screen.findByText('in_progress.pdf')).toBeInTheDocument();
    expect(screen.getByText('Processing')).toBeInTheDocument();

    // After 100ms poll interval, polling updates the document to COMPLETED ("Ready")
    await waitFor(
      () => {
        expect(docApi.getDocumentStatus).toHaveBeenCalledWith(10);
        expect(screen.getByText('Ready')).toBeInTheDocument();
      },
      { timeout: 3000 }
    );
  });
});
