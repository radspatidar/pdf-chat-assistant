import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { UploadDropzone } from '../components/documents/UploadDropzone.jsx';
import { ToastProvider } from '../context/ToastContext.jsx';
import * as docApi from '../api/documents.js';
import { ApiError } from '../api/client.js';

function renderUploadDropzone(onUploadSuccess = vi.fn()) {
  return render(
    <ToastProvider>
      <UploadDropzone onUploadSuccess={onUploadSuccess} />
    </ToastProvider>
  );
}

describe('UploadDropzone Component', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('rejects non-PDF files with clear error message', async () => {
    renderUploadDropzone();

    const input = screen.getByTestId('pdf-upload-input');
    const imageFile = new File(['dummy-image-content'], 'avatar.png', { type: 'image/png' });

    fireEvent.change(input, { target: { files: [imageFile] } });

    expect(await screen.findByText(/only pdf documents \(\.pdf\) are supported/i)).toBeInTheDocument();
    expect(screen.queryByText('avatar.png')).not.toBeInTheDocument();
  });

  it('rejects files larger than 20 MB', async () => {
    renderUploadDropzone();

    const input = screen.getByTestId('pdf-upload-input');
    const largeFile = new File(['x'], 'large_document.pdf', { type: 'application/pdf' });
    Object.defineProperty(largeFile, 'size', { value: 21 * 1024 * 1024 });

    fireEvent.change(input, { target: { files: [largeFile] } });

    expect(await screen.findByText(/exceeds the maximum allowed limit of 20 MB/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /upload and process/i })).not.toBeInTheDocument();
  });

  it('rejects 0-byte empty files', async () => {
    renderUploadDropzone();

    const input = screen.getByTestId('pdf-upload-input');
    const emptyFile = new File([], 'empty.pdf', { type: 'application/pdf' });

    fireEvent.change(input, { target: { files: [emptyFile] } });

    expect(await screen.findByText(/selected pdf file is empty/i)).toBeInTheDocument();
  });

  it('accepts valid PDF, displays filename, file size, and upload button', async () => {
    const user = userEvent.setup();
    renderUploadDropzone();

    const input = screen.getByTestId('pdf-upload-input');
    const validFile = new File(['%PDF-1.4 test content'], 'spring_framework.pdf', {
      type: 'application/pdf',
    });

    await user.upload(input, validFile);

    expect(screen.getByText('spring_framework.pdf')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /upload and process/i })).toBeInTheDocument();
  });

  it('allows user to clear selected file before uploading', async () => {
    const user = userEvent.setup();
    renderUploadDropzone();

    const input = screen.getByTestId('pdf-upload-input');
    const validFile = new File(['%PDF-1.4 test content'], 'sample.pdf', {
      type: 'application/pdf',
    });

    await user.upload(input, validFile);
    expect(screen.getByText('sample.pdf')).toBeInTheDocument();

    const removeBtn = screen.getByRole('button', { name: /remove selected file/i });
    await user.click(removeBtn);

    expect(screen.queryByText('sample.pdf')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /upload and process/i })).not.toBeInTheDocument();
  });

  it('handles successful upload and invokes onUploadSuccess callback', async () => {
    const user = userEvent.setup();
    const onUploadSuccess = vi.fn();

    const mockUploadedDoc = {
      id: 55,
      originalFilename: 'architecture_guide.pdf',
      status: 'PROCESSING',
      fileSize: 1048576,
      createdAt: new Date().toISOString(),
    };

    vi.spyOn(docApi, 'uploadDocument').mockResolvedValueOnce(mockUploadedDoc);

    renderUploadDropzone(onUploadSuccess);

    const input = screen.getByTestId('pdf-upload-input');
    const validFile = new File(['%PDF-1.4 binary'], 'architecture_guide.pdf', {
      type: 'application/pdf',
    });

    await user.upload(input, validFile);

    const uploadBtn = screen.getByRole('button', { name: /upload and process/i });
    await user.click(uploadBtn);

    await waitFor(() => {
      expect(docApi.uploadDocument).toHaveBeenCalledWith(validFile, expect.any(Function));
      expect(onUploadSuccess).toHaveBeenCalledWith(mockUploadedDoc);
      // Selected file should be reset after success
      expect(screen.queryByRole('button', { name: /upload and process/i })).not.toBeInTheDocument();
    });
  });

  it('displays error banner when upload request fails', async () => {
    const user = userEvent.setup();
    vi.spyOn(docApi, 'uploadDocument').mockRejectedValueOnce(
      new ApiError('Encrypted or password-protected PDF files are not supported', 400, 'BAD_REQUEST')
    );

    renderUploadDropzone();

    const input = screen.getByTestId('pdf-upload-input');
    const validFile = new File(['%PDF-1.4 encrypted'], 'locked.pdf', {
      type: 'application/pdf',
    });

    await user.upload(input, validFile);
    await user.click(screen.getByRole('button', { name: /upload and process/i }));

    expect(
      await screen.findByText('Encrypted or password-protected PDF files are not supported')
    ).toBeInTheDocument();
  });
});
