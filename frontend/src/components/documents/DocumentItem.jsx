import React, { useState } from 'react';
import { FileText, RotateCcw, AlertTriangle, Layers, Calendar, HardDrive } from 'lucide-react';
import { StatusBadge } from './StatusBadge.jsx';
import { Button } from '../ui/Button.jsx';
import { formatBytes } from './UploadDropzone.jsx';

export function formatDate(isoString) {
  if (!isoString) return '—';
  try {
    const date = new Date(isoString);
    return new Intl.DateTimeFormat('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
      hour: 'numeric',
      minute: '2-digit',
    }).format(date);
  } catch {
    return isoString;
  }
}

export function DocumentItem({ document, onRetry }) {
  const [isRetrying, setIsRetrying] = useState(false);

  const handleRetryClick = async () => {
    if (isRetrying || !onRetry) return;
    setIsRetrying(true);
    try {
      await onRetry(document.id);
    } finally {
      setIsRetrying(false);
    }
  };

  const isFailed = (document.status || '').toUpperCase() === 'FAILED';

  return (
    <div style={styles.container}>
      <div style={styles.mainRow}>
        <div style={styles.fileIconWrapper}>
          <FileText size={20} color="var(--color-primary)" />
        </div>

        <div style={styles.infoCol}>
          <div style={styles.titleRow}>
            <span style={styles.filename} title={document.originalFilename}>
              {document.originalFilename}
            </span>
            <StatusBadge status={document.status} size="sm" />
          </div>

          <div style={styles.metaRow}>
            {document.fileSize && (
              <span style={styles.metaItem}>
                <HardDrive size={13} color="var(--color-text-muted)" />
                {formatBytes(document.fileSize)}
              </span>
            )}

            {document.pageCount != null && (
              <span style={styles.metaItem}>
                <Layers size={13} color="var(--color-text-muted)" />
                {document.pageCount} {document.pageCount === 1 ? 'page' : 'pages'}
              </span>
            )}

            {document.chunkCount != null && (
              <span style={styles.metaItem}>
                {document.chunkCount} chunks
              </span>
            )}

            {document.createdAt && (
              <span style={styles.metaItem}>
                <Calendar size={13} color="var(--color-text-muted)" />
                {formatDate(document.createdAt)}
              </span>
            )}
          </div>
        </div>

        {/* Retry button strictly visible only for FAILED status */}
        {isFailed && (
          <div style={styles.actionCol}>
            <Button
              variant="outline"
              size="sm"
              icon={RotateCcw}
              isLoading={isRetrying}
              disabled={isRetrying}
              onClick={handleRetryClick}
            >
              Retry
            </Button>
          </div>
        )}
      </div>

      {/* Error message callout if status is FAILED */}
      {isFailed && document.errorMessage && (
        <div style={styles.errorBox}>
          <AlertTriangle size={14} color="var(--color-danger)" style={{ flexShrink: 0, marginTop: '2px' }} />
          <span style={styles.errorMessage}>
            {document.errorMessage}
          </span>
        </div>
      )}
    </div>
  );
}

const styles = {
  container: {
    display: 'flex',
    flexDirection: 'column',
    padding: '16px 20px',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-lg)',
    boxShadow: 'var(--shadow-xs)',
    gap: '12px',
    transition: 'border-color var(--transition-fast), box-shadow var(--transition-fast)',
  },
  mainRow: {
    display: 'flex',
    alignItems: 'center',
    gap: '16px',
    minWidth: 0,
  },
  fileIconWrapper: {
    width: '40px',
    height: '40px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-primary-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  infoCol: {
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
    flex: 1,
    minWidth: 0,
  },
  titleRow: {
    display: 'flex',
    alignItems: 'center',
    gap: '10px',
    minWidth: 0,
    flexWrap: 'wrap',
  },
  filename: {
    fontSize: 'var(--font-size-sm)',
    fontWeight: 600,
    color: 'var(--color-text-primary)',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
    maxWidth: '450px',
  },
  metaRow: {
    display: 'flex',
    alignItems: 'center',
    gap: '14px',
    flexWrap: 'wrap',
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
  },
  metaItem: {
    display: 'flex',
    alignItems: 'center',
    gap: '4px',
  },
  actionCol: {
    flexShrink: 0,
  },
  errorBox: {
    display: 'flex',
    alignItems: 'flex-start',
    gap: '8px',
    padding: '8px 12px',
    backgroundColor: 'var(--color-danger-bg)',
    border: '1px solid var(--color-danger-border)',
    borderRadius: 'var(--radius-md)',
    fontSize: 'var(--font-size-xs)',
  },
  errorMessage: {
    color: 'var(--color-danger)',
    lineHeight: 1.4,
  },
};
