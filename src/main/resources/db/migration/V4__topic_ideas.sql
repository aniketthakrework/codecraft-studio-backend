-- Milestone 2, slice 3: AI-generated topic ideas.

ALTER TABLE topics
    ADD COLUMN rationale         TEXT,
    ADD COLUMN key_points        JSONB        NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN source            VARCHAR(20)  NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN normalized_title  VARCHAR(255),
    ADD COLUMN generation_job_id UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL;

COMMENT ON COLUMN topics.description IS 'One-sentence hook shown on topic cards';

-- Same normalisation as Topic.normalize(): lower-case, non-alphanumerics collapsed to single spaces.
UPDATE topics
SET normalized_title = btrim(regexp_replace(lower(title), '[^a-z0-9]+', ' ', 'g'));

ALTER TABLE topics
    ALTER COLUMN normalized_title SET NOT NULL;

-- Prevents the same idea being stored twice (AI tends to repeat itself across runs).
CREATE UNIQUE INDEX uq_topics_normalized_title ON topics (normalized_title);
CREATE INDEX idx_topics_difficulty ON topics (difficulty_level);
CREATE INDEX idx_topics_created_at ON topics (created_at DESC);

INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('8c2e4f6a-1b3d-4a5c-9e7f-0a2b4c6d8e10',
        'topic.generate',
        1,
        'Video topic ideas for the channel, avoiding existing topics.',
        'You are the content strategist for "{{channelName}}", a YouTube channel about software engineering and software craftsmanship. '
            || 'Propose video topics that each teach one concrete idea in depth, are technically accurate, and matter to working developers. '
            || 'Prefer "how it works internally", trade-offs, and practical judgement over trivia. Avoid clickbait and vague listicles. '
            || 'Reply only with JSON matching the schema.',
        'Propose {{count}} new video topic ideas.

Category: {{category}}
Audience level: {{audience}}
Focus: {{focus}}

Categories:
- PROGRAMMING_FUNDAMENTALS: Java, Python, OOP, data structures and algorithms, collections, concurrency, memory management
- SOFTWARE_ARCHITECTURE: monoliths, microservices, distributed systems, event-driven design, system design, design patterns, databases, API design
- SOFTWARE_CRAFTSMANSHIP: clean code, SOLID, clean architecture, refactoring, unit and integration testing, code review, maintainability
- MODERN_DEVELOPMENT: Spring Boot, Angular, REST APIs, Docker, Kubernetes, cloud, CI/CD, AI-assisted development

Audience levels: BEGINNER, JUNIOR, INTERMEDIATE, SENIOR, ARCHITECT.

For each idea provide:
- title: specific and searchable, at most 80 characters
- hook: one sentence that makes a developer want to watch
- rationale: one or two sentences on why this matters in real work
- keyPoints: 3 to 6 concrete points the video must cover, in teaching order
- category and difficulty from the lists above

Do not repeat or closely resemble any of these existing topics:
{{existingTitles}}');
