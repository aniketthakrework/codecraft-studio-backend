-- Milestone 1: foundation schema. All timestamps are UTC (timestamptz).

CREATE TABLE channels
(
    id                 UUID PRIMARY KEY,
    name               VARCHAR(150) NOT NULL,
    channel_url        VARCHAR(500),
    youtube_channel_id VARCHAR(100),
    description        TEXT,
    default_language   VARCHAR(10)  NOT NULL DEFAULT 'en',
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_channels_name UNIQUE (name)
);

CREATE TABLE topics
(
    id               UUID PRIMARY KEY,
    title            VARCHAR(255) NOT NULL,
    description      TEXT,
    category         VARCHAR(50),
    difficulty_level VARCHAR(30),
    status           VARCHAR(30)  NOT NULL DEFAULT 'IDEA',
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_topics_status ON topics (status);
CREATE INDEX idx_topics_category ON topics (category);

CREATE TABLE video_projects
(
    id                      UUID PRIMARY KEY,
    channel_id              UUID         NOT NULL REFERENCES channels (id),
    topic_id                UUID REFERENCES topics (id),
    title                   VARCHAR(255) NOT NULL,
    video_format            VARCHAR(20)  NOT NULL,
    target_duration_seconds INTEGER      NOT NULL CHECK (target_duration_seconds > 0),
    language                VARCHAR(10)  NOT NULL,
    audience_level          VARCHAR(30)  NOT NULL,
    visual_style            VARCHAR(30)  NOT NULL,
    status                  VARCHAR(30)  NOT NULL,
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_video_projects_channel ON video_projects (channel_id);
CREATE INDEX idx_video_projects_topic ON video_projects (topic_id);
CREATE INDEX idx_video_projects_status ON video_projects (status);
CREATE INDEX idx_video_projects_updated_at ON video_projects (updated_at DESC);
