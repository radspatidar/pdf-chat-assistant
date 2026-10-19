CREATE TABLE message_sources (
    id BIGSERIAL PRIMARY KEY,
    message_id BIGINT NOT NULL,
    chunk_id BIGINT NOT NULL,
    similarity_score DOUBLE PRECISION,
    CONSTRAINT fk_message_sources_message
        FOREIGN KEY (message_id)
        REFERENCES messages(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_message_sources_chunk
        FOREIGN KEY (chunk_id)
        REFERENCES document_chunks(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_message_sources_message_id
    ON message_sources(message_id);

CREATE INDEX idx_message_sources_chunk_id
    ON message_sources(chunk_id);
