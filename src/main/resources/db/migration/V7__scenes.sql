-- Milestone 2, slice 6: scenes planned from the approved script.

CREATE TABLE scenes
(
    id                UUID PRIMARY KEY,
    project_id        UUID         NOT NULL REFERENCES video_projects (id) ON DELETE CASCADE,
    script_id         UUID         NOT NULL REFERENCES scripts (id) ON DELETE CASCADE,
    sequence_number   INTEGER      NOT NULL,
    section_index     INTEGER,
    title             VARCHAR(200) NOT NULL,
    narration         TEXT         NOT NULL,
    duration_seconds  INTEGER      NOT NULL,
    visual_type       VARCHAR(20)  NOT NULL, -- PRESENTER | ANIMATION | DIAGRAM | CODE_DEMO | IMAGE | VIDEO_CLIP
    visual_prompt     TEXT         NOT NULL,
    code_snippet      TEXT,
    code_language     VARCHAR(30),
    required_assets   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    status            VARCHAR(20)  NOT NULL, -- PLANNED (media states come with Milestone 3)
    edited            BOOLEAN      NOT NULL DEFAULT FALSE,
    generation_job_id UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Not unique: reordering renumbers scenes one by one inside a transaction.
CREATE INDEX idx_scenes_project_sequence ON scenes (project_id, sequence_number);
CREATE INDEX idx_scenes_generation_job ON scenes (generation_job_id);

INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('d7c9e1a3-6b8c-4fad-9e4a-5f7b9c1d3e65',
        'scene.plan',
        1,
        'Splits an approved script into scenes with visual plans.',
        'You are the video director for the YouTube channel "{{channelName}}", which explains software engineering. '
            || 'You turn an approved narration script into scenes and decide what is on screen for each. '
            || 'Never change the narration. Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Format: {{videoFormat}}, target length {{targetSeconds}} seconds, narrated at {{wordsPerMinute}} words per minute.
Preferred visual style: {{visualStyle}}

Approved script ({{scriptWords}} words):
{{script}}

Split the script into scenes, in order. Rules:
- Copy the narration word for word. Together the scenes must contain the whole script exactly once, in order.
- A scene covers one idea and lasts about 15 to 60 seconds. Long sections become several scenes; a scene never
  spans two sections. Give the 1-based sectionIndex the narration comes from.
- visualType is one of:
  PRESENTER (the host on camera; for the opening and closing only),
  ANIMATION (a programmatic animation of a process, e.g. a key moving into a bucket),
  DIAGRAM (a static technical diagram, e.g. buckets and linked nodes),
  CODE_DEMO (syntax-highlighted code; codeSnippet and codeLanguage are required),
  IMAGE (a supporting illustration),
  VIDEO_CLIP (stock footage or a screen recording).
- Prefer ANIMATION, DIAGRAM and CODE_DEMO for technical content. Never use IMAGE or VIDEO_CLIP to show code,
  numbers or precise text: those must be CODE_DEMO, DIAGRAM or ANIMATION, which are rendered programmatically.
- visualPrompt: exactly what the viewer sees and how it changes as the narration is spoken, concrete enough to
  build the visual from (shapes, labels, values, highlights, transitions).
- codeSnippet: short, correct, compilable code (at most about 15 lines) for CODE_DEMO scenes, otherwise null.
  codeLanguage such as "java", otherwise null.
- requiredAssets: the media files the scene needs, e.g. "SVG diagram: 16 buckets", "presenter clip". An empty
  list if none.
- title: a few words naming the scene.

Editor''s instructions: {{instructions}}'),
       ('e8d0f2b4-7c9d-4a0e-8f5b-6a8c0d2e4f76',
        'scene.visual',
        1,
        'Re-plans what is on screen for one scene, keeping its narration.',
        'You are the video director for the YouTube channel "{{channelName}}". You design the visual for one scene '
            || 'of a technical explainer video. Do not change the narration. Reply only with JSON matching the schema.',
        'Video: {{title}}
Audience: {{audience}}
Format: {{videoFormat}}; preferred visual style: {{visualStyle}}

Scene {{sequenceNumber}} of {{sceneCount}}: "{{sceneTitle}}"
Narration (spoken while the visual is shown):
{{narration}}

Previous scene narration: {{previousNarration}}
Next scene narration: {{nextNarration}}

Current visual: {{currentVisualType}} — {{currentVisualPrompt}}

Design a better visual for this scene, following the editor''s instructions: {{instructions}}

visualType is one of PRESENTER, ANIMATION, DIAGRAM, CODE_DEMO, IMAGE, VIDEO_CLIP. Never use IMAGE or VIDEO_CLIP
for code, numbers or precise text. For CODE_DEMO give a short, correct, compilable codeSnippet and its
codeLanguage; otherwise both are null. Give a title, a concrete visualPrompt (what is seen and how it changes
with the narration) and requiredAssets (an empty list if none).');
