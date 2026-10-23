import React, { useState, useRef, useCallback } from 'react';
import { UploadCloud, FileText, X, AlertCircle, CheckCircle2 } from 'lucide-react';
import { Button } from '../ui/Button.jsx';
import { uploadDocument } from '../../api/documents.js';
import { useToast } from '../../context/ToastContext.jsx';

const MAX_FILE_SIZE_BYTES = 20 * 1024 * 1024; // 20 MB backend limit

export function formatBytes(bytes, decimals = 1) {
  if (!bytes || bytes === 0) return '0 B';
  const k = 1024;
  const dm = decimals < 0 ? 0 : decimals;
  const sizes = ['B', 'KB', 'MB', 'GB'];
  const i = Math.floor(Math.log(bytes) / Math.log(k));
  return `${parseFloat((bytes / Math.pow(k, i)).toFixed(dm))} ${sizes[i]}`;
}

export function UploadDropzone({ onUploadSuccess }) {
  const [isDragOver, setIsDragOver] = useState(false);
  const [selectedFile, setSelectedFile] = useState(null);
  const [validationError, setValidationError] = useState(null);
  const [isUploading, setIsUploading] = useState(false);
  const [uploadProgress, setUploadProgress] = useState(0);

  const fileInputRef = useRef(null);
  const toast = useToast();

  const validateFile = useCallback((file) => {
    setValidationError(null);

    if (!file) {
      return false;
    }

    const isPdfType = file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf');
    if (!isPdfType) {
      const err = `Invalid file type "${file.name}". Only PDF documents (.pdf) are supported.`;
      setValidationError(err);
      return false;
    }

    if (file.size > MAX_FILE_SIZE_BYTES) {
      const err = `File size (${formatBytes(file.size)}) exceeds the maximum allowed limit of 20 MB.`;
      setValidationError(err);
      return false;
    }

    if (file.size === 0) {
      const err = 'Selected PDF file is empty (0 bytes).';
      setValidationError(err);
      return false;
    }

    return true;
  }, []);

  const handleFileSelection = (file) => {
    if (validateFile(file)) {
      setSelectedFile(file);
      setValidationError(null);
    } else {
      setSelectedFile(null);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
    }
  };

  const handleDragOver = (e) => {
    e.preventDefault();
    e.stopPropagation();
    if (!isUploading) setIsDragOver(true);
  };

  const handleDragLeave = (e) => {
    e.preventDefault();
    e.stopPropagation();
    setIsDragOver(false);
  };

  const handleDrop = (e) => {
    e.preventDefault();
    e.stopPropagation();
    setIsDragOver(false);

    if (isUploading) return;

    if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
      handleFileSelection(e.dataTransfer.files[0]);
    }
  };

  const handleFileInputChange = (e) => {
    if (e.target.files && e.target.files.length > 0) {
      handleFileSelection(e.target.files[0]);
    }
  };

  const handleClearSelection = () => {
    setSelectedFile(null);
    setValidationError(null);
    setUploadProgress(0);
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  const handleUpload = async () => {
    if (!selectedFile || isUploading) return;

    setIsUploading(true);
    setUploadProgress(0);
    setValidationError(null);

    try {
      const doc = await uploadDocument(selectedFile, (percent) => {
        setUploadProgress(percent);
      });

      toast.success(`"${selectedFile.name}" uploaded successfully. Processing started.`);
      handleClearSelection();

      if (onUploadSuccess) {
        onUploadSuccess(doc);
      }
    } catch (err) {
      const message = err.message || 'Failed to upload document. Please try again.';
      setValidationError(message);
    } finally {
      setIsUploading(false);
    }
  };

  return (
    <div style={styles.card}>
      <input
        ref={fileInputRef}
        type="file"
        accept="application/pdf,.pdf"
        onChange={handleFileInputChange}
        style={{ display: 'none' }}
        id="pdf-upload-input"
        data-testid="pdf-upload-input"
      />

      <div
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
        style={{
          ...styles.dropArea,
          borderColor: isDragOver
            ? 'var(--color-primary)'
            : validationError
            ? 'var(--color-danger)'
            : 'var(--color-border)',
          backgroundColor: isDragOver
            ? 'var(--color-primary-subtle)'
            : 'var(--color-bg-surface)',
        }}
      >
        <div style={styles.iconCircle}>
          <UploadCloud size={24} color={isDragOver ? 'var(--color-primary)' : 'var(--color-text-secondary)'} />
        </div>

        <div style={styles.textContainer}>
          <p style={styles.titleText}>
            <span style={{ fontWeight: 600 }}>Click to browse</span> or drag & drop your PDF file here
          </p>
          <p style={styles.hintText}>
            Supports standard PDF documents up to 20 MB
          </p>
        </div>

        <Button
          variant="secondary"
          size="sm"
          disabled={isUploading}
          onClick={() => fileInputRef.current && fileInputRef.current.click()}
        >
          Select PDF
        </Button>
      </div>

      {/* Selected file preview */}
      {selectedFile && (
        <div style={styles.filePreviewContainer}>
          <div style={styles.fileInfo}>
            <div style={styles.fileIcon}>
              <FileText size={20} color="var(--color-primary)" />
            </div>
            <div style={styles.fileDetails}>
              <span style={styles.fileName}>{selectedFile.name}</span>
              <span style={styles.fileSize}>{formatBytes(selectedFile.size)}</span>
            </div>
          </div>

          <div style={styles.actions}>
            {!isUploading && (
              <button
                onClick={handleClearSelection}
                style={styles.removeBtn}
                title="Remove selection"
                aria-label="Remove selected file"
              >
                <X size={16} color="var(--color-text-muted)" />
              </button>
            )}

            <Button
              variant="primary"
              size="sm"
              isLoading={isUploading}
              disabled={isUploading}
              onClick={handleUpload}
            >
              {isUploading ? `Uploading ${uploadProgress}%` : 'Upload and Process'}
            </Button>
          </div>
        </div>
      )}

      {/* Upload progress bar */}
      {isUploading && (
        <div style={styles.progressContainer}>
          <div style={styles.progressTrack}>
            <div style={{ ...styles.progressBar, width: `${uploadProgress}%` }} />
          </div>
          <span style={styles.progressText}>{uploadProgress}% uploaded</span>
        </div>
      )}

      {/* Validation or upload error banner */}
      {validationError && (
        <div style={styles.errorBanner} role="alert">
          <AlertCircle size={16} color="var(--color-danger)" />
          <span style={styles.errorText}>{validationError}</span>
        </div>
      )}
    </div>
  );
}

const styles = {
  card: {
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-lg)',
    padding: '24px',
    boxShadow: 'var(--shadow-xs)',
    display: 'flex',
    flexDirection: 'column',
    gap: '16px',
  },
  dropArea: {
    border: '2px dashed var(--color-border)',
    borderRadius: 'var(--radius-md)',
    padding: '32px 24px',
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    textAlign: 'center',
    gap: '12px',
    transition: 'all var(--transition-fast)',
    cursor: 'pointer',
  },
  iconCircle: {
    width: '48px',
    height: '48px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-bg-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
  },
  textContainer: {
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
  },
  titleText: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-primary)',
  },
  hintText: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
  },
  filePreviewContainer: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '12px 16px',
    backgroundColor: 'var(--color-bg-subtle)',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--color-border)',
  },
  fileInfo: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
    minWidth: 0,
  },
  fileIcon: {
    width: '36px',
    height: '36px',
    borderRadius: 'var(--radius-sm)',
    backgroundColor: 'var(--color-primary-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  fileDetails: {
    display: 'flex',
    flexDirection: 'column',
    gap: '2px',
    minWidth: 0,
  },
  fileName: {
    fontSize: 'var(--font-size-sm)',
    fontWeight: 500,
    color: 'var(--color-text-primary)',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
  },
  fileSize: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
  },
  actions: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
  },
  removeBtn: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    padding: '6px',
    borderRadius: 'var(--radius-sm)',
    cursor: 'pointer',
    background: 'transparent',
    border: 'none',
  },
  progressContainer: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
  },
  progressTrack: {
    width: '100%',
    height: '6px',
    backgroundColor: 'var(--color-bg-muted)',
    borderRadius: 'var(--radius-full)',
    overflow: 'hidden',
  },
  progressBar: {
    height: '100%',
    backgroundColor: 'var(--color-primary)',
    borderRadius: 'var(--radius-full)',
    transition: 'width 200ms ease',
  },
  progressText: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
    textAlign: 'right',
  },
  errorBanner: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    padding: '10px 14px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-danger-bg)',
    border: '1px solid var(--color-danger-border)',
  },
  errorText: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-danger)',
  },
};
