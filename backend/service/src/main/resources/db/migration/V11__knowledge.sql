CREATE TABLE knowledge_entities
(
    id                UUID PRIMARY KEY,
    source_version_id UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id      UUID                     NOT NULL,
    model             VARCHAR(100)             NOT NULL,
    prompt_version    VARCHAR(50)              NOT NULL,
    confidence        NUMERIC(4, 3)            NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    name              TEXT                     NOT NULL,
    normalized_name   TEXT                     NOT NULL,
    entity_type       VARCHAR(100)             NOT NULL,
    description       TEXT,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uk_knowledge_entity UNIQUE (source_version_id, entity_type, normalized_name)
);

CREATE TABLE knowledge_concepts
(
    id                UUID PRIMARY KEY,
    source_version_id UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id      UUID                     NOT NULL,
    model             VARCHAR(100)             NOT NULL,
    prompt_version    VARCHAR(50)              NOT NULL,
    confidence        NUMERIC(4, 3)            NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    name              TEXT                     NOT NULL,
    normalized_name   TEXT                     NOT NULL,
    description       TEXT,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uk_knowledge_concept UNIQUE (source_version_id, normalized_name)
);

CREATE TABLE knowledge_claims
(
    id                UUID PRIMARY KEY,
    source_version_id UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id      UUID                     NOT NULL,
    model             VARCHAR(100)             NOT NULL,
    prompt_version    VARCHAR(50)              NOT NULL,
    confidence        NUMERIC(4, 3)            NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    chunk_id          UUID                     NOT NULL REFERENCES document_chunks (id) ON DELETE CASCADE,
    text              TEXT                     NOT NULL,
    evidence_quote    TEXT                     NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE knowledge_mentions
(
    id                UUID PRIMARY KEY,
    source_version_id UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id      UUID                     NOT NULL,
    model             VARCHAR(100)             NOT NULL,
    prompt_version    VARCHAR(50)              NOT NULL,
    confidence        NUMERIC(4, 3)            NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    chunk_id          UUID                     NOT NULL REFERENCES document_chunks (id) ON DELETE CASCADE,
    subject_kind      VARCHAR(20)              NOT NULL CHECK (subject_kind IN ('ENTITY', 'CONCEPT')),
    subject_id        UUID                     NOT NULL,
    evidence_quote    TEXT                     NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE knowledge_relationships
(
    id                 UUID PRIMARY KEY,
    source_version_id  UUID                     NOT NULL REFERENCES source_versions (id) ON DELETE CASCADE,
    workspace_id       UUID                     NOT NULL,
    model              VARCHAR(100)             NOT NULL,
    prompt_version     VARCHAR(50)              NOT NULL,
    confidence         NUMERIC(4, 3)            NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    subject_kind       VARCHAR(20)              NOT NULL CHECK (subject_kind IN ('ENTITY', 'CONCEPT')),
    subject_id         UUID                     NOT NULL,
    predicate          VARCHAR(100)             NOT NULL,
    raw_predicate      TEXT,
    object_kind        VARCHAR(20)              NOT NULL CHECK (object_kind IN ('ENTITY', 'CONCEPT')),
    object_id          UUID                     NOT NULL,
    evidence_chunk_id  UUID                     NOT NULL REFERENCES document_chunks (id) ON DELETE CASCADE,
    evidence_quote     TEXT                     NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_knowledge_entities_ws_version ON knowledge_entities (workspace_id, source_version_id);
CREATE INDEX idx_knowledge_concepts_ws_version ON knowledge_concepts (workspace_id, source_version_id);
CREATE INDEX idx_knowledge_claims_ws_version ON knowledge_claims (workspace_id, source_version_id);
CREATE INDEX idx_knowledge_claims_chunk ON knowledge_claims (chunk_id);
CREATE INDEX idx_knowledge_mentions_ws_version ON knowledge_mentions (workspace_id, source_version_id);
CREATE INDEX idx_knowledge_mentions_chunk ON knowledge_mentions (chunk_id);
CREATE INDEX idx_knowledge_mentions_subject ON knowledge_mentions (subject_id);
CREATE INDEX idx_knowledge_relationships_ws_version ON knowledge_relationships (workspace_id, source_version_id);
CREATE INDEX idx_knowledge_relationships_subject ON knowledge_relationships (subject_id);
CREATE INDEX idx_knowledge_relationships_object ON knowledge_relationships (object_id);
CREATE INDEX idx_knowledge_relationships_chunk ON knowledge_relationships (evidence_chunk_id);
