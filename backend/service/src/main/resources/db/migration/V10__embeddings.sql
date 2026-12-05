CREATE TABLE embedding_models
(
    id         UUID PRIMARY KEY,
    provider   VARCHAR(50)              NOT NULL,
    model      VARCHAR(200)             NOT NULL,
    dimensions INTEGER                  NOT NULL CHECK (dimensions > 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uk_embedding_model UNIQUE (provider, model, dimensions)
);

CREATE TABLE chunk_embeddings
(
    chunk_id           UUID                     NOT NULL REFERENCES document_chunks (id) ON DELETE CASCADE,
    embedding_model_id UUID                     NOT NULL REFERENCES embedding_models (id),
    source_version_id  UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id       UUID                     NOT NULL,
    content_hash       CHAR(64)                 NOT NULL,
    embedding          VECTOR                   NOT NULL,
    dimensions         INTEGER                  NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    PRIMARY KEY (chunk_id, embedding_model_id),
    CONSTRAINT chk_embedding_dims CHECK (vector_dims(embedding) = dimensions)
);

CREATE INDEX idx_chunk_embeddings_ws_version ON chunk_embeddings (workspace_id, source_version_id);

INSERT INTO embedding_models (id, provider, model, dimensions)
VALUES ('6f0ecf77-25f1-4a6b-90ae-f6f2dbeedb50', 'ollama', 'nomic-embed-text', 768);

CREATE INDEX idx_chunk_emb_hnsw_nomic768 ON chunk_embeddings
    USING hnsw ((embedding::vector(768)) vector_cosine_ops)
    WHERE embedding_model_id = '6f0ecf77-25f1-4a6b-90ae-f6f2dbeedb50';
