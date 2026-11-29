-- Milestone 2, slice 4: grounded research. Research belongs to a project (manual projects have no topic).

CREATE TABLE research_sources
(
    id              UUID PRIMARY KEY,
    project_id      UUID          NOT NULL REFERENCES video_projects (id) ON DELETE CASCADE,
    url             VARCHAR(2000) NOT NULL,
    title           VARCHAR(500),
    source_type     VARCHAR(30)   NOT NULL,
    origin          VARCHAR(20)   NOT NULL, -- AI | MANUAL
    reason          TEXT,
    link_status     VARCHAR(20)   NOT NULL, -- UNCHECKED | OK | BROKEN | BLOCKED
    http_status     INTEGER,
    content_excerpt TEXT,
    fetched_at      TIMESTAMPTZ,
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_research_sources_project_url UNIQUE (project_id, url)
);

CREATE TABLE research_facts
(
    id                  UUID PRIMARY KEY,
    project_id          UUID        NOT NULL REFERENCES video_projects (id) ON DELETE CASCADE,
    source_id           UUID REFERENCES research_sources (id) ON DELETE SET NULL,
    claim               TEXT        NOT NULL,
    explanation         TEXT,
    confidence          VARCHAR(10) NOT NULL,
    verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- PENDING | VERIFIED | REJECTED
    reviewer_note       TEXT,
    sort_order          INTEGER     NOT NULL DEFAULT 0,
    generation_job_id   UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    version             BIGINT      NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_research_facts_project ON research_facts (project_id, sort_order);
CREATE INDEX idx_research_facts_source ON research_facts (source_id);

ALTER TABLE video_projects
    ADD COLUMN research_summary      TEXT,
    ADD COLUMN research_outline      JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN research_completed_at TIMESTAMPTZ;

INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('9d3f5a7b-2c4e-4b6d-8f0a-1b3c5d7e9f21',
        'research.plan',
        1,
        'Chooses authoritative pages to read for a video.',
        'You are a meticulous technical researcher for the YouTube channel "{{channelName}}". '
            || 'You choose authoritative primary sources: official documentation, specifications and reference source code. '
            || 'Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Points the video should cover:
{{keyPoints}}

Propose up to {{maxSources}} web pages that best support these points.
Use only these domains (or their subdomains): {{allowedDomains}}.
For source code on GitHub, use repositories of the openjdk organisation only.
Give exact, stable URLs you are confident exist, preferring the canonical page for the current LTS release.
Do not invent URLs; if unsure, propose fewer pages.

For each page give: url, title, sourceType (OFFICIAL_DOCS, SPECIFICATION, SOURCE_CODE or ARTICLE)
and reason (one sentence on what it supports).

Already chosen by the editor (do not repeat): {{existingUrls}}'),
       ('ae4f6b8c-3d5f-4c7e-9a1b-2c4d6e8f0a32',
        'research.brief',
        1,
        'Writes a fact-checked research brief strictly from fetched source excerpts.',
        'You are a technical fact-checker preparing a research brief for a video on "{{channelName}}". '
            || 'Use ONLY the source excerpts provided. Every fact you attribute to a source must be stated in that excerpt. '
            || 'Keep sourced facts separate from your own explanations. Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Points to cover:
{{keyPoints}}

Sources (cite them by id):
{{sources}}

Write:
- summary: 3 to 5 sentences on what the video must teach.
- facts: 8 to 20 precise technical facts. For each give
  claim (one sentence),
  explanation (how to say it simply for this audience),
  sourceRef (the id, e.g. "S2", of the excerpt that states the claim, or null if it is your own explanation),
  confidence (HIGH, MEDIUM or LOW).
- outline: the teaching order for the video as short section titles.

Never cite a source for something it does not say. Prefer exact numbers and names from the sources.');
