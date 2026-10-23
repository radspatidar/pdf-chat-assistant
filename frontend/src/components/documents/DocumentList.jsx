import React, { useState, useMemo } from 'react';
import { Search, RefreshCw, FolderOpen, AlertCircle, FileText } from 'lucide-react';
import { DocumentItem } from './DocumentItem.jsx';
import { DocumentListSkeleton } from '../ui/Skeleton.jsx';
import { Button } from '../ui/Button.jsx';
import { Alert } from '../ui/Alert.jsx';

export function DocumentList({
  documents = [],
  isLoading = false,
  error = null,
  onRefresh,
  onRetry,
}) {
  const [searchQuery, setSearchQuery] = useState('');

  const filteredDocuments = useMemo(() => {
    if (!searchQuery.trim()) return documents;
    const q = searchQuery.toLowerCase().trim();
    return documents.filter((doc) =>
      doc.originalFilename?.toLowerCase().includes(q)
    );
  }, [documents, searchQuery]);

  return (
    <div style={styles.container}>
      {/* List toolbar */}
      <div style={styles.toolbar}>
        <div style={styles.searchWrapper}>
          <Search size={16} color="var(--color-text-muted)" style={styles.searchIcon} />
          <input
            type="text"
            placeholder="Search documents by filename..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            style={styles.searchInput}
            aria-label="Search documents by filename"
          />
        </div>

        <div style={styles.toolbarActions}>
          <Button
            variant="outline"
            size="sm"
            icon={RefreshCw}
            isLoading={isLoading}
            disabled={isLoading}
            onClick={onRefresh}
            title="Refresh document list"
          >
            Refresh
          </Button>
        </div>
      </div>

      {/* Error state */}
      {error && !isLoading && (
        <Alert variant="danger" title="Unable to load documents">
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '16px', marginTop: '6px' }}>
            <span>{error}</span>
            <Button variant="secondary" size="sm" onClick={onRefresh}>
              Try Again
            </Button>
          </div>
        </Alert>
      )}

      {/* Loading state */}
      {isLoading && <DocumentListSkeleton rows={3} />}

      {/* Empty state: No documents at all */}
      {!isLoading && !error && documents.length === 0 && (
        <div style={styles.emptyState}>
          <div style={styles.emptyIconCircle}>
            <FolderOpen size={32} color="var(--color-text-muted)" />
          </div>
          <h4 style={styles.emptyTitle}>No documents in your library yet</h4>
          <p style={styles.emptySubtitle}>
            Upload your first PDF document above to start indexing and preparing for semantic Q&A.
          </p>
        </div>
      )}

      {/* Empty search results state */}
      {!isLoading && !error && documents.length > 0 && filteredDocuments.length === 0 && (
        <div style={styles.emptyState}>
          <div style={styles.emptyIconCircle}>
            <Search size={28} color="var(--color-text-muted)" />
          </div>
          <h4 style={styles.emptyTitle}>No documents match your search</h4>
          <p style={styles.emptySubtitle}>
            No documents found matching "{searchQuery}". Try clearing your search query.
          </p>
          <Button
            variant="outline"
            size="sm"
            onClick={() => setSearchQuery('')}
            style={{ marginTop: '12px' }}
          >
            Clear Search
          </Button>
        </div>
      )}

      {/* Document Items List */}
      {!isLoading && !error && filteredDocuments.length > 0 && (
        <div style={styles.list}>
          <div style={styles.countHeader}>
            <span style={styles.countText}>
              Showing {filteredDocuments.length} {filteredDocuments.length === 1 ? 'document' : 'documents'}
            </span>
          </div>

          <div style={styles.itemsWrapper}>
            {filteredDocuments.map((doc) => (
              <DocumentItem
                key={doc.id}
                document={doc}
                onRetry={onRetry}
              />
            ))}
          </div>
        </div>
      )}
    </div>
  );
}

const styles = {
  container: {
    display: 'flex',
    flexDirection: 'column',
    gap: '16px',
    width: '100%',
  },
  toolbar: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: '16px',
    flexWrap: 'wrap',
  },
  searchWrapper: {
    position: 'relative',
    display: 'flex',
    alignItems: 'center',
    flex: 1,
    minWidth: '240px',
  },
  searchIcon: {
    position: 'absolute',
    left: '12px',
    pointerEvents: 'none',
  },
  searchInput: {
    width: '100%',
    height: '38px',
    padding: '8px 12px 8px 36px',
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-primary)',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-md)',
    outline: 'none',
    transition: 'border-color var(--transition-fast)',
  },
  toolbarActions: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
  },
  list: {
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
  },
  countHeader: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  countText: {
    fontSize: 'var(--font-size-xs)',
    fontWeight: 600,
    color: 'var(--color-text-muted)',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
  },
  itemsWrapper: {
    display: 'flex',
    flexDirection: 'column',
    gap: '10px',
  },
  emptyState: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    padding: '48px 24px',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px dashed var(--color-border)',
    borderRadius: 'var(--radius-lg)',
    textAlign: 'center',
    gap: '8px',
  },
  emptyIconCircle: {
    width: '56px',
    height: '56px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-bg-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: '8px',
  },
  emptyTitle: {
    fontSize: 'var(--font-size-base)',
    fontWeight: 600,
    color: 'var(--color-text-primary)',
  },
  emptySubtitle: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-muted)',
    maxWidth: '400px',
    lineHeight: 1.5,
  },
};
