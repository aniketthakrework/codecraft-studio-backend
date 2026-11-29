-- Milestone 5: YouTube metadata and export packages.

CREATE TABLE publish_metadata
(
    id                UUID PRIMARY KEY,
    project_id        UUID         NOT NULL UNIQUE REFERENCES video_projects (id) ON DELETE CASCADE,
    title             VARCHAR(100) NOT NULL,
    title_options     JSONB        NOT NULL DEFAULT '[]'::jsonb,
    description       TEXT         NOT NULL, -- body only; chapters, sources and hashtags are added on export
    tags              JSONB        NOT NULL DEFAULT '[]'::jsonb,
    hashtags          JSONB        NOT NULL DEFAULT '[]'::jsonb,
    include_chapters  BOOLEAN      NOT NULL DEFAULT TRUE,
    include_sources   BOOLEAN      NOT NULL DEFAULT TRUE,
    edited            BOOLEAN      NOT NULL DEFAULT FALSE,
    generation_job_id UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE export_packages
(
    id                UUID PRIMARY KEY,
    project_id        UUID         NOT NULL REFERENCES video_projects (id) ON DELETE CASCADE,
    folder            VARCHAR(500) NOT NULL, -- relative to the workspace root
    files             JSONB        NOT NULL, -- [{name, size}]
    generation_job_id UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_export_packages_project ON export_packages (project_id, created_at DESC);

INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('2c3d4e5f-1a0b-4c9d-8e7f-7a6b5c4d3e10',
        'publish.metadata',
        1,
        'Writes YouTube titles, description, tags and hashtags for a finished video.',
        'You write YouTube metadata for the channel "{{channelName}}", which explains software engineering clearly and '
            || 'accurately. Titles are specific and honest (no clickbait, no ALL CAPS, no emoji). Descriptions are '
            || 'plain text. Only state what the video covers. Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Length: {{minutes}} minutes

What the video teaches:
{{summary}}

Sections, in order:
{{sections}}

Key verified facts:
{{facts}}

Write:
- titles: 3 to 5 title options, each under 70 characters, with the main search term early.
- description: 2 short paragraphs (under 120 words in total) on what the viewer will learn and who it is for.
  Do not include chapters, timestamps, links, hashtags or a call to subscribe; the app adds those.
- tags: 10 to 15 search phrases, lowercase, most specific first.
- hashtags: exactly 3, each starting with #, no spaces.');
