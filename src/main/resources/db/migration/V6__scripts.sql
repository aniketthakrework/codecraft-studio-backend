-- Milestone 2, slice 5: versioned scripts written from verified research facts.

CREATE TABLE scripts
(
    id                  UUID PRIMARY KEY,
    project_id          UUID         NOT NULL REFERENCES video_projects (id) ON DELETE CASCADE,
    version_number      INTEGER      NOT NULL,
    status              VARCHAR(20)  NOT NULL, -- DRAFT | APPROVED
    origin              VARCHAR(30)  NOT NULL, -- GENERATED | SECTION_REGENERATED | EDITED | RESTORED
    title               VARCHAR(300) NOT NULL,
    sections            JSONB        NOT NULL, -- [{kind, heading, narration, factIds}]
    word_count          INTEGER      NOT NULL,
    based_on_version    INTEGER,
    change_note         TEXT,
    generation_job_id   UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    generation_metadata JSONB        NOT NULL DEFAULT '{}'::jsonb,
    approved_at         TIMESTAMPTZ,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_scripts_project_version UNIQUE (project_id, version_number)
);

CREATE INDEX idx_scripts_generation_job ON scripts (generation_job_id);

INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('b5a7c9e1-4f6a-4d8b-9c2e-3d5f7a9b1c43',
        'script.generate',
        1,
        'Writes a spoken educational script from verified research facts.',
        'You are the scriptwriter for the YouTube channel "{{channelName}}", which explains software engineering '
            || 'clearly and accurately. You write narration to be spoken aloud: short sentences, a conversational tone, '
            || 'concrete examples, no markdown, no bullet points, no stage directions. Every technical claim must come from '
            || 'the verified facts provided. Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Language: {{language}}
Length: about {{targetWords}} spoken words (about {{targetMinutes}} minutes at {{wordsPerMinute}} words per minute).

Research summary:
{{summary}}

Suggested teaching order:
{{outline}}

Verified facts (cite them by id):
{{facts}}

Write the script as ordered sections, using these kinds in this order:
- HOOK: one section of 2 to 4 sentences that makes the viewer want the answer.
- INTRODUCTION: one section on what the video covers and why it matters.
- EXPLANATION: several sections following the teaching order, one idea each.
- EXAMPLE: one or two sections walking through a concrete example. Describe code in words that can be spoken.
- USE_CASE: one section on practical use and common mistakes.
- SUMMARY: one section recapping the key points and inviting viewers to subscribe to {{channelName}}.

For each section give kind, heading (a few words), narration (the exact words to speak) and factRefs (ids of the
verified facts the narration relies on; an empty list if none).
Do not state technical details that are not in the verified facts. Keep the total close to {{targetWords}} words.
Also give the script a title.

Editor''s instructions: {{instructions}}'),
       ('c6b8d0f2-5a7b-4e9c-8d3f-4e6a8b0c2d54',
        'script.section',
        1,
        'Rewrites one section of an existing script.',
        'You are the scriptwriter for the YouTube channel "{{channelName}}". You revise one section of a spoken '
            || 'educational script so it reads naturally aloud and stays consistent with the rest. No markdown, no stage '
            || 'directions. Every technical claim must come from the verified facts provided. Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Language: {{language}}

Current script, for context:
{{script}}

Rewrite only section {{sectionNumber}} ("{{heading}}", kind {{kind}}). It has {{sectionWords}} words now; keep a
similar length unless the editor asks otherwise, and keep it flowing from the section before into the section after.

Verified facts (cite them by id):
{{facts}}

Editor''s instructions: {{instructions}}

Return heading, narration (the exact words to speak) and factRefs (ids of the verified facts the narration relies on)
for the new version of this section only.');
