-- Milestone 2, slices 1–2: persistent background jobs, AI usage/cost tracking, versioned prompts.

CREATE TABLE workflow_jobs
(
    id               UUID PRIMARY KEY,
    project_id       UUID REFERENCES video_projects (id) ON DELETE CASCADE,
    job_type         VARCHAR(50)  NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    payload          JSONB,
    result           JSONB,
    progress         INTEGER      NOT NULL DEFAULT 0 CHECK (progress BETWEEN 0 AND 100),
    progress_message VARCHAR(500),
    attempts         INTEGER      NOT NULL DEFAULT 0,
    max_attempts     INTEGER      NOT NULL DEFAULT 3 CHECK (max_attempts > 0),
    idempotency_key  VARCHAR(200),
    error_message    TEXT,
    cancel_requested BOOLEAN      NOT NULL DEFAULT FALSE,
    run_after        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    locked_by        VARCHAR(100),
    locked_at        TIMESTAMPTZ,
    started_at       TIMESTAMPTZ,
    completed_at     TIMESTAMPTZ,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_workflow_jobs_idempotency_key UNIQUE (idempotency_key)
);

-- The worker polls for QUEUED jobs whose run_after has passed.
CREATE INDEX idx_workflow_jobs_queue ON workflow_jobs (status, run_after, created_at);
CREATE INDEX idx_workflow_jobs_project ON workflow_jobs (project_id, created_at DESC);

CREATE TABLE api_usage
(
    id             UUID PRIMARY KEY,
    project_id     UUID REFERENCES video_projects (id) ON DELETE SET NULL,
    job_id         UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    provider       VARCHAR(30)    NOT NULL,
    operation      VARCHAR(100)   NOT NULL,
    model          VARCHAR(100)   NOT NULL,
    prompt_name    VARCHAR(100),
    prompt_version INTEGER,
    input_units    BIGINT         NOT NULL DEFAULT 0,
    output_units   BIGINT         NOT NULL DEFAULT 0,
    estimated_cost NUMERIC(14, 6) NOT NULL DEFAULT 0, -- USD
    version        BIGINT         NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_api_usage_created_at ON api_usage (created_at);
CREATE INDEX idx_api_usage_project ON api_usage (project_id);

CREATE TABLE prompt_templates
(
    id            UUID PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    version       INTEGER      NOT NULL,
    description   TEXT,
    system_prompt TEXT         NOT NULL,
    user_template TEXT         NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_prompt_templates_name_version UNIQUE (name, version)
);

-- At most one active version per prompt.
CREATE UNIQUE INDEX uq_prompt_templates_active ON prompt_templates (name) WHERE active;

-- Placeholders use {{name}} syntax (rendered by PromptTemplateService).
INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('6a0f3c1e-2b7d-4e8a-9c45-1d3e5f7a9b20',
        'ai.health-check',
        1,
        'Minimal round-trip used to verify the text provider, key and structured output.',
        'You are a connectivity check for a software tool. Reply only with JSON matching the schema.',
        'Confirm you are reachable. Set status to "ok" and put a one-sentence greeting for the channel "{{channelName}}" in message.');
