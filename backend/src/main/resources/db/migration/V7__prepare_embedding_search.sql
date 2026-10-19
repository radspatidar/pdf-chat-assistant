-- Change to the selected model's 384 dimensions.
-- Existing vectors are cleared because vectors from another
-- model/dimension cannot be reused as multilingual-e5-small embeddings.
ALTER TABLE document_chunks
    ALTER COLUMN embedding TYPE VECTOR(384)
    USING NULL::VECTOR(384);

-- Record which model produced each stored embedding.
ALTER TABLE document_chunks
    ADD COLUMN embedding_model VARCHAR(150),
    ADD COLUMN embedding_dimensions INTEGER,
    ADD COLUMN embedding_created_at TIMESTAMP;

-- Support PostgreSQL full-text keyword search.
ALTER TABLE document_chunks
    ADD COLUMN search_vector TSVECTOR
    GENERATED ALWAYS AS (
        to_tsvector('simple', COALESCE(content, ''))
    ) STORED;

CREATE INDEX idx_document_chunks_search_vector
    ON document_chunks USING GIN (search_vector);

-- Prepare approximate cosine nearest-neighbor search.
CREATE INDEX idx_document_chunks_embedding_hnsw
    ON document_chunks
    USING HNSW (embedding vector_cosine_ops);

-- Record PDF content hashes for duplicate detection.
ALTER TABLE documents
    ADD COLUMN sha256 VARCHAR(64);

-- Permit the same file for different users, but prevent
-- duplicate records for the same user and PDF.
CREATE UNIQUE INDEX uq_documents_user_sha256
    ON documents(user_id, sha256)
    WHERE sha256 IS NOT NULL;
