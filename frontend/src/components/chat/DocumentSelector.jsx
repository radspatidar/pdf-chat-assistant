import React, { useState } from 'react';
import {
  FileText,
  ChevronDown,
  ChevronUp,
  CheckSquare,
  Square,
  AlertCircle,
  RefreshCw,
  Info,
} from 'lucide-react';
import { Badge } from '../ui/Badge.jsx';
import { Button } from '../ui/Button.jsx';

/**
 * PDF Chat Assistant — Document Selector Component
 *
 * Allows users to restrict question retrieval to specific completed documents,
 * or query across all completed documents in their library.
 * Strictly enforces backend rule: Only COMPLETED documents are eligible for selection.
 */
export function DocumentSelector({
  documents = [],
  selectedDocIds = [],
  onSelectionChange,
  isLoading = false,
  onRefresh,
}) {
  const [isOpen, setIsOpen] = useState(false);

  // Eligible documents must have status COMPLETED
  const completedDocs = documents.filter((d) => d.status === 'COMPLETED');
  const hasCompletedDocs = completedDocs.length > 0;

  const handleToggleDoc = (docId) => {
    if (selectedDocIds.includes(docId)) {
      onSelectionChange(selectedDocIds.filter((id) => id !== docId));
    } else {
      onSelectionChange([...selectedDocIds, docId]);
    }
  };

  const handleSelectAllReady = () => {
    const readyIds = completedDocs.map((d) => d.id);
    onSelectionChange(readyIds);
  };

  const handleClearSelection = () => {
    onSelectionChange([]);
  };

  // Determine current scope label
  let scopeLabel = 'All ready documents';
  if (selectedDocIds.length > 0) {
    scopeLabel = `${selectedDocIds.length} of ${completedDocs.length} selected`;
  } else if (hasCompletedDocs) {
    scopeLabel = `All ${completedDocs.length} ready documents`;
  } else {
    scopeLabel = 'No ready documents';
  }

  return (
    <div style={styles.container} data-testid="document-selector">
      {/* Selector Header Bar */}
      <div style={styles.headerBar}>
        <div style={styles.headerLeft}>
          <FileText size={16} color="var(--color-primary)" />
          <span style={styles.headerTitle}>Document Filter:</span>
          <span style={styles.scopeBadge} data-testid="document-scope-label">
            {scopeLabel}
          </span>
        </div>

        <div style={styles.headerActions}>
          {onRefresh && (
            <button
              onClick={onRefresh}
              disabled={isLoading}
              style={styles.refreshBtn}
              title="Refresh document list"
              aria-label="Refresh document list"
            >
              <RefreshCw
                size={14}
                style={{
                  animation: isLoading ? 'spin 1s linear infinite' : undefined,
                }}
              />
            </button>
          )}

          <button
            onClick={() => setIsOpen(!isOpen)}
            style={styles.toggleBtn}
            aria-expanded={isOpen}
            data-testid="toggle-doc-selector-btn"
          >
            <span>{isOpen ? 'Hide Options' : 'Choose Documents'}</span>
            {isOpen ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
          </button>
        </div>
      </div>

      {/* Expanded Document Picker Panel */}
      {isOpen && (
        <div style={styles.dropdownPanel} data-testid="document-picker-panel">
          <div style={styles.controlsBar}>
            <span style={styles.helpText}>
              Select specific documents to restrict retrieval, or leave unselected to search all ready documents.
            </span>

            {hasCompletedDocs && (
              <div style={styles.bulkBtnGroup}>
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={handleSelectAllReady}
                  data-testid="select-all-ready-btn"
                >
                  Select All Ready
                </Button>
                {selectedDocIds.length > 0 && (
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={handleClearSelection}
                    data-testid="clear-selection-btn"
                  >
                    Clear Filter
                  </Button>
                )}
              </div>
            )}
          </div>

          {/* List of documents */}
          {documents.length === 0 ? (
            <div style={styles.emptyState}>
              <Info size={18} color="var(--color-text-muted)" />
              <span>No documents found in library. Upload PDFs in the Document Library first.</span>
            </div>
          ) : !hasCompletedDocs ? (
            <div style={styles.warningState}>
              <AlertCircle size={18} color="var(--color-warning)" />
              <span>
                No processed documents are ready. Documents must reach "Ready" status before they can be queried.
              </span>
            </div>
          ) : (
            <div style={styles.documentList}>
              {documents.map((doc) => {
                const isCompleted = doc.status === 'COMPLETED';
                const isChecked = selectedDocIds.includes(doc.id);

                return (
                  <div
                    key={doc.id}
                    style={{
                      ...styles.docRow,
                      ...(isCompleted ? styles.docRowEligible : styles.docRowIneligible),
                    }}
                    data-testid={`doc-row-${doc.id}`}
                  >
                    <label
                      style={{
                        ...styles.checkboxLabel,
                        cursor: isCompleted ? 'pointer' : 'not-allowed',
                      }}
                    >
                      <input
                        type="checkbox"
                        checked={isChecked}
                        disabled={!isCompleted}
                        onChange={() => handleToggleDoc(doc.id)}
                        style={styles.checkboxInput}
                        aria-label={`Select ${doc.originalFilename}`}
                      />
                      <span
                        style={{
                          ...styles.docFilename,
                          opacity: isCompleted ? 1 : 0.6,
                        }}
                        title={doc.originalFilename}
                      >
                        {doc.originalFilename}
                      </span>
                    </label>

                    <div style={styles.docBadges}>
                      {doc.status === 'COMPLETED' ? (
                        <Badge variant="success" size="sm">
                          Ready
                        </Badge>
                      ) : doc.status === 'PROCESSING' ? (
                        <Badge variant="warning" size="sm">
                          Processing
                        </Badge>
                      ) : (
                        <Badge variant="danger" size="sm">
                          Failed
                        </Badge>
                      )}

                      {isCompleted && typeof doc.chunkCount === 'number' && (
                        <span style={styles.chunkMeta}>{doc.chunkCount} chunks</span>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

const styles = {
  container: {
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-lg)',
    overflow: 'hidden',
    boxShadow: 'var(--shadow-xs)',
  },
  headerBar: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '10px 16px',
    backgroundColor: 'var(--color-bg-surface)',
  },
  headerLeft: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    flexWrap: 'wrap',
  },
  headerTitle: {
    fontSize: 'var(--font-size-xs)',
    fontWeight: 600,
    color: 'var(--color-text-secondary)',
  },
  scopeBadge: {
    fontSize: '11px',
    fontWeight: 600,
    backgroundColor: 'var(--color-primary-subtle)',
    color: 'var(--color-primary)',
    padding: '2px 8px',
    borderRadius: 'var(--radius-full)',
    border: '1px solid var(--color-primary-border)',
  },
  headerActions: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
  },
  refreshBtn: {
    padding: '6px',
    borderRadius: 'var(--radius-sm)',
    color: 'var(--color-text-muted)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'transparent',
    border: 'none',
    cursor: 'pointer',
    transition: 'color var(--transition-fast)',
  },
  toggleBtn: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
    fontSize: 'var(--font-size-xs)',
    fontWeight: 500,
    color: 'var(--color-primary)',
    padding: '4px 8px',
    borderRadius: 'var(--radius-sm)',
    backgroundColor: 'transparent',
    border: 'none',
    cursor: 'pointer',
  },
  dropdownPanel: {
    padding: '12px 16px 16px',
    borderTop: '1px solid var(--color-border)',
    backgroundColor: 'var(--color-bg-subtle)',
    display: 'flex',
    flexDirection: 'column',
    gap: '10px',
  },
  controlsBar: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    flexWrap: 'wrap',
    gap: '8px',
  },
  helpText: {
    fontSize: '11px',
    color: 'var(--color-text-muted)',
    flex: 1,
  },
  bulkBtnGroup: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
  },
  emptyState: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    padding: '12px',
    backgroundColor: 'var(--color-bg-surface)',
    borderRadius: 'var(--radius-md)',
    border: '1px dashed var(--color-border)',
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
  },
  warningState: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    padding: '12px',
    backgroundColor: 'var(--color-warning-bg)',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--color-warning-border)',
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-warning)',
  },
  documentList: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
    maxHeight: '180px',
    overflowY: 'auto',
    paddingRight: '4px',
  },
  docRow: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '8px 12px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    gap: '12px',
  },
  docRowEligible: {
    opacity: 1,
  },
  docRowIneligible: {
    backgroundColor: 'var(--color-bg-subtle)',
    borderColor: 'var(--color-border)',
  },
  checkboxLabel: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    flex: 1,
    minWidth: 0,
  },
  checkboxInput: {
    cursor: 'pointer',
  },
  docFilename: {
    fontSize: 'var(--font-size-xs)',
    fontWeight: 500,
    color: 'var(--color-text-primary)',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
  },
  docBadges: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    flexShrink: 0,
  },
  chunkMeta: {
    fontSize: '11px',
    color: 'var(--color-text-muted)',
  },
};
