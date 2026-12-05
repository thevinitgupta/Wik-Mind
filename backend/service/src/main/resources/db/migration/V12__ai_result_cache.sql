CREATE TABLE ai_result_cache
(
    cache_key      CHAR(64) PRIMARY KEY,
    task           VARCHAR(100)             NOT NULL,
    model          VARCHAR(200)             NOT NULL,
    prompt_version VARCHAR(50)              NOT NULL,
    result         JSONB                    NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
