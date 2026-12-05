CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE documents
(
    id                UUID PRIMARY KEY,
    source_version_id UUID                     NOT NULL UNIQUE REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id      UUID                     NOT NULL,
    title             TEXT,
    content_type      VARCHAR(255)             NOT NULL,
    page_count        INTEGER,
    char_count        INTEGER                  NOT NULL,
    structure_key     VARCHAR(1024)            NOT NULL,
    parser            VARCHAR(100)             NOT NULL,
    parser_version    VARCHAR(50)              NOT NULL,
    metadata          JSONB                    NOT NULL DEFAULT '{}',
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE document_chunks
(
    id                        UUID PRIMARY KEY,
    document_id               UUID                     NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    source_version_id         UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id              UUID                     NOT NULL,
    chunking_strategy         VARCHAR(50)              NOT NULL,
    chunk_index               INTEGER                  NOT NULL,
    chunk_type                VARCHAR(20)              NOT NULL,
    section_path              TEXT[]                   NOT NULL DEFAULT '{}',
    content                   TEXT                     NOT NULL,
    content_hash              CHAR(64)                 NOT NULL,
    token_count               INTEGER                  NOT NULL,
    page_start                INTEGER,
    page_end                  INTEGER,
    char_start                INTEGER                  NOT NULL,
    char_end                  INTEGER                  NOT NULL,
    summary                   TEXT,
    keywords                  TEXT[],
    hypothetical_questions    JSONB,
    enrichment_status         VARCHAR(20)              NOT NULL DEFAULT 'PENDING',
    enrichment_model          VARCHAR(100),
    enrichment_prompt_version VARCHAR(50),
    enriched_at               TIMESTAMP WITH TIME ZONE,
    knowledge_extracted_at    TIMESTAMP WITH TIME ZONE,
    search_vector             TSVECTOR,
    created_at                TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uk_chunk_version_strategy_index UNIQUE (source_version_id, chunking_strategy, chunk_index)
);

CREATE INDEX idx_chunks_workspace_version ON document_chunks (workspace_id, source_version_id);
CREATE INDEX idx_chunks_content_hash ON document_chunks (content_hash);
CREATE INDEX idx_chunks_search_vector ON document_chunks USING GIN (search_vector);
