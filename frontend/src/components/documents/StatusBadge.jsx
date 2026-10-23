import React from 'react';
import { Badge } from '../ui/Badge.jsx';
import { CheckCircle2, AlertCircle, Loader2 } from 'lucide-react';

/**
 * Status badge for Document entity status:
 * - "PROCESSING": In-flight PDF extraction, chunking, or embedding.
 * - "COMPLETED": Fully processed, vectorized, and ready for search.
 * - "FAILED": Extraction or processing error, eligible for retry.
 *
 * @param {{ status: string, size?: 'sm'|'md' }} props
 */
export function StatusBadge({ status, size = 'md' }) {
  const normalized = (status || '').toUpperCase();

  if (normalized === 'COMPLETED') {
    return (
      <Badge variant="success" size={size} icon={CheckCircle2}>
        Ready
      </Badge>
    );
  }

  if (normalized === 'PROCESSING') {
    return (
      <Badge variant="warning" size={size} style={{ gap: '6px' }}>
        <Loader2 size={size === 'sm' ? 10 : 12} style={{ animation: 'spin 1.2s linear infinite' }} />
        Processing
      </Badge>
    );
  }

  if (normalized === 'FAILED') {
    return (
      <Badge variant="danger" size={size} icon={AlertCircle}>
        Failed
      </Badge>
    );
  }

  return (
    <Badge variant="default" size={size}>
      {status || 'Unknown'}
    </Badge>
  );
}
