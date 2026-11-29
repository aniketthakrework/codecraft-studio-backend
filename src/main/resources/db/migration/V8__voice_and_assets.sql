-- Milestone 3, slice 1: voice profiles and generated media (scene narration first).

CREATE TABLE voice_profiles
(
    id         UUID PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    voice_id   VARCHAR(100),          -- provider voice id; NULL = configured default voice
    model_id   VARCHAR(100),          -- NULL = provider default model
    settings   JSONB        NOT NULL, -- {stability, similarityBoost, style, speed, speakerBoost}
    is_default BOOLEAN      NOT NULL DEFAULT FALSE,
    version    BIGINT       NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- At most one default profile.
CREATE UNIQUE INDEX uq_voice_profiles_default ON voice_profiles (is_default) WHERE is_default;

INSERT INTO voice_profiles (id, name, settings, is_default)
VALUES ('f9e1a3c5-8d0e-4b1f-9a6c-7b9d1e3f5a87',
        'Narrator',
        '{"stability": 0.5, "similarityBoost": 0.75, "style": 0.0, "speed": 1.0, "speakerBoost": true}',
        TRUE);

CREATE TABLE assets
(
    id                  UUID PRIMARY KEY,
    project_id          UUID         NOT NULL REFERENCES video_projects (id) ON DELETE CASCADE,
    scene_id            UUID REFERENCES scenes (id) ON DELETE CASCADE,
    asset_type          VARCHAR(30)  NOT NULL, -- NARRATION_AUDIO (visual types come later)
    storage_path        VARCHAR(500) NOT NULL, -- relative to the workspace root
    file_name           VARCHAR(200) NOT NULL,
    file_size           BIGINT       NOT NULL,
    mime_type           VARCHAR(100) NOT NULL,
    provider            VARCHAR(30)  NOT NULL,
    duration_ms         BIGINT,
    source_hash         VARCHAR(64)  NOT NULL,
    voice_profile_id    UUID REFERENCES voice_profiles (id) ON DELETE SET NULL,
    generation_job_id   UUID REFERENCES workflow_jobs (id) ON DELETE SET NULL,
    generation_metadata JSONB        NOT NULL DEFAULT '{}'::jsonb,
    timings             JSONB        NOT NULL DEFAULT '[]'::jsonb, -- [{word, startMs, endMs}]
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- One current asset of each type per scene.
CREATE UNIQUE INDEX uq_assets_scene_type ON assets (scene_id, asset_type) WHERE scene_id IS NOT NULL;
CREATE INDEX idx_assets_project ON assets (project_id, asset_type);
