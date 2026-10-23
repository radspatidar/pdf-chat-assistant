import React, { useState, useEffect, useRef, useCallback } from 'react';
import { UploadDropzone } from '../components/documents/UploadDropzone.jsx';
import { DocumentList } from '../components/documents/DocumentList.jsx';
import { getDocuments, getDocumentStatus, retryDocument } from '../api/documents.js';
import { useToast } from '../context/ToastContext.jsx';

export function DocumentsPage({ pollIntervalMs = 3000 } = {}) {
  const [documents, setDocuments] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);

  const isPollingRef = useRef(false);
  const toast = useToast();

  // Load document library
  const loadDocuments = useCallback(async (isInitial = false) => {
    if (isInitial) setIsLoading(true);
    setError(null);
    try {
      const data = await getDocuments();
      setDocuments(Array.isArray(data) ? data : []);
    } catch (err) {
      const msg = err.message || 'Failed to load document library. Please try again.';
      setError(msg);
      toast.error(msg);
    } finally {
      if (isInitial) setIsLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    loadDocuments(true);
  }, [loadDocuments]);

  // Active polling for documents with status "PROCESSING"
  useEffect(() => {
    const processingDocs = documents.filter(
      (doc) => (doc.status || '').toUpperCase() === 'PROCESSING'
    );

    if (processingDocs.length === 0) {
      return;
    }

    const pollInterval = setInterval(async () => {
      if (isPollingRef.current) return;
      isPollingRef.current = true;

      try {
        const updates = await Promise.all(
          processingDocs.map(async (doc) => {
            try {
              const updatedDoc = await getDocumentStatus(doc.id);
              return updatedDoc;
            } catch (err) {
              console.warn(`Polling status error for document id=${doc.id}:`, err);
              return null;
            }
          })
        );

        setDocuments((prevDocs) => {
          let hasChanges = false;
          const nextDocs = prevDocs.map((existing) => {
            const match = updates.find((u) => u && u.id === existing.id);
            if (match && (match.status !== existing.status || match.chunkCount !== existing.chunkCount)) {
              hasChanges = true;
              if (match.status === 'COMPLETED') {
                toast.success(`Processing complete for "${match.originalFilename}" (${match.chunkCount || 0} chunks ready).`);
              } else if (match.status === 'FAILED') {
                toast.error(`Processing failed for "${match.originalFilename}".`);
              }
              return match;
            }
            return existing;
          });

          return hasChanges ? nextDocs : prevDocs;
        });
      } finally {
        isPollingRef.current = false;
      }
    }, pollIntervalMs);

    return () => {
      clearInterval(pollInterval);
    };
  }, [documents, toast, pollIntervalMs]);

  // Handle successful upload from UploadDropzone
  const handleUploadSuccess = useCallback((newDocument) => {
    if (!newDocument || !newDocument.id) return;

    setDocuments((prev) => {
      const filtered = prev.filter((d) => d.id !== newDocument.id);
      return [newDocument, ...filtered];
    });
  }, []);

  // Handle retry processing on a failed document
  const handleRetry = useCallback(async (documentId) => {
    try {
      const updatedDoc = await retryDocument(documentId);
      toast.info(`Retry initiated for "${updatedDoc.originalFilename}".`);

      setDocuments((prev) =>
        prev.map((d) => (d.id === documentId ? updatedDoc : d))
      );
    } catch (err) {
      const msg = err.message || 'Failed to retry processing.';
      toast.error(msg);
      throw err;
    }
  }, [toast]);

  return (
    <div style={styles.pageContainer}>
      <div style={styles.sectionHeader}>
        <div>
          <h1 style={styles.sectionTitle}>Document Management</h1>
          <p style={styles.sectionSubtitle}>
            Upload, inspect, and manage indexed PDF documents for grounded hybrid retrieval
          </p>
        </div>
      </div>

      {/* Upload Zone */}
      <section aria-labelledby="upload-section-heading">
        <h2 id="upload-section-heading" style={styles.hiddenHeading}>Upload Document</h2>
        <UploadDropzone onUploadSuccess={handleUploadSuccess} />
      </section>

      {/* Document Library Table/List */}
      <section aria-labelledby="library-section-heading" style={{ marginTop: '8px' }}>
        <h2 id="library-section-heading" style={styles.hiddenHeading}>Indexed Documents</h2>
        <DocumentList
          documents={documents}
          isLoading={isLoading}
          error={error}
          onRefresh={() => loadDocuments(false)}
          onRetry={handleRetry}
        />
      </section>
    </div>
  );
}

const styles = {
  pageContainer: {
    display: 'flex',
    flexDirection: 'column',
    gap: '24px',
    width: '100%',
  },
  sectionHeader: {
    display: 'flex',
    alignItems: 'flex-start',
    justifyContent: 'space-between',
    paddingBottom: '8px',
  },
  sectionTitle: {
    fontSize: 'var(--font-size-xl)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
    letterSpacing: '-0.02em',
  },
  sectionSubtitle: {
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-muted)',
    marginTop: '4px',
  },
  hiddenHeading: {
    position: 'absolute',
    width: '1px',
    height: '1px',
    padding: 0,
    margin: '-1px',
    overflow: 'hidden',
    clip: 'rect(0, 0, 0, 0)',
    whiteSpace: 'nowrap',
    border: 0,
  },
};
