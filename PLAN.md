# CodeCraft Studio — Project Plan

**Version:** 1.0  
**Status:** Planning / Initial Development  
**Product:** CodeCraft Studio  
**YouTube brand:** Algo Craft by Aniket  
**Channel:** https://youtube.com/@algocraftbyaniket  
**Initial environment:** Windows 11, 16 GB RAM, local development

---

## 1. Project Overview

CodeCraft Studio is a local-first, AI-assisted video production platform for creating educational YouTube videos about
software engineering and software craftsmanship.

The application should transform a topic into a complete video-production package:

**Topic → Research → Script → Scenes → Narration → Visuals → Render → Review → Export → Manual YouTube upload**

The first version is for personal use on a Windows laptop. It will not be publicly hosted and will not require
production cloud infrastructure.

### Primary objectives

1. Generate software engineering topic ideas.
2. Research topics using reliable technical sources.
3. Generate structured educational scripts.
4. Split scripts into scenes.
5. Generate narration using a text-to-speech provider.
6. Create diagrams, code demonstrations, animations and supporting images.
7. Assemble scenes into a video using FFmpeg.
8. Generate subtitles, thumbnails and YouTube metadata.
9. Allow manual review and scene-level regeneration.
10. Export a ready-to-upload video package.

The immediate objective is to generate one high-quality Java HashMap explainer video end to end.

---

## 2. Brand and Content Strategy

### Existing YouTube channel

- **Channel name:** Algo Craft by Aniket
- **URL:** https://youtube.com/@algocraftbyaniket
- **Internal application name:** CodeCraft Studio

CodeCraft Studio is the production software. Algo Craft by Aniket remains the publishing brand. Do not create a new
YouTube channel as part of the MVP.

### Main content domain

**Software Engineering and Software Craftsmanship**

Content pillars:

1. **Programming fundamentals:** Java, Python, OOP, DSA, collections, concurrency, memory management.
2. **Software architecture:** Monoliths, microservices, distributed systems, event-driven architecture, system design,
   design patterns, database architecture and API design.
3. **Software craftsmanship:** Clean code, SOLID, clean architecture, refactoring, unit testing, integration testing,
   code reviews and maintainability.
4. **Modern development:** Spring Boot, Angular, REST APIs, Docker, Kubernetes, cloud, CI/CD and AI-assisted
   development.

### Target audience

The channel should support beginner programmers, junior developers, intermediate engineers, senior engineers and
software architects. Each video project should record its intended audience level.

### Video styles

Support a mix of:

- Animated educational explainers.
- AI-presenter segments.
- Code demonstrations.
- Architecture diagrams.
- Terminal demonstrations.
- Technical illustrations and motion graphics.

The presenter is optional. Technical visuals and explanations should remain the focus.

---

## 3. Initial Video Specifications

Default long-form configuration:

| Attribute    | Default                             |
|--------------|-------------------------------------|
| Language     | English                             |
| Resolution   | 1920 × 1080                         |
| Aspect ratio | 16:9                                |
| Frame rate   | 30 FPS                              |
| Container    | MP4                                 |
| Video codec  | H.264                               |
| Audio codec  | AAC                                 |
| Duration     | 8–10 minutes                        |
| Narration    | AI-generated, provider configurable |
| Subtitle     | SRT                                 |
| Publishing   | Manual initially                    |

Also plan for YouTube Shorts (30–60 seconds), but prioritize long-form production in the first MVP.

---

## 4. Technology Stack

| Layer                  | Technology                       |
|------------------------|----------------------------------|
| Frontend               | Angular                          |
| Backend                | Java 21, Spring Boot 3.x         |
| Build                  | Maven                            |
| Database               | PostgreSQL                       |
| ORM                    | Spring Data JPA                  |
| Migrations             | Flyway                           |
| API documentation      | OpenAPI / Swagger                |
| Local database runtime | Docker Compose                   |
| Video rendering        | FFmpeg                           |
| Diagrams               | Mermaid / SVG                    |
| Text generation        | OpenAI API                       |
| Voice generation       | ElevenLabs, optional             |
| Image generation       | OpenAI Image API, optional       |
| Storage                | Local filesystem                 |
| Tests                  | JUnit 5, Mockito, Testcontainers |
| Version control        | Git / GitHub                     |

Confirm compatible stable versions during setup. Do not add cloud services to the MVP without a clear requirement.

---

## 5. Architecture

### Architectural approach

Use a **modular monolith** for the Spring Boot application. Avoid splitting the MVP into multiple microservices.

Keep video rendering isolated from HTTP request processing. A local renderer/worker can execute FFmpeg jobs so
long-running rendering does not block REST requests.

### High-level architecture

```text
Angular frontend (localhost:4200)
             |
             v
Spring Boot REST API (localhost:8080)
             |
     +-------+---------+---------+
     |       |         |         |
  Channel  Topic    Research   Script
     |       |         |         |
     +-------+---------+---------+
             |
       AI provider adapters
       /       |        \
   OpenAI  ElevenLabs  Image API
             |
       Scene and media
             |
       Persistent job table
             |
       Local video renderer
             |
           FFmpeg
             |
      Local project storage
             |
       Final MP4 + assets
             |
       Manual YouTube upload

PostgreSQL (localhost:5432)
```

### Backend modules

- **channel:** channel configuration and defaults.
- **topic:** topic ideas, categories, selection and status.
- **research:** source collection, summaries and technical references.
- **script:** structured script generation, editing and versioning.
- **ai:** provider adapters for text, voice, images and optional presenter.
- **scene:** scene ordering, narration, duration and visual instructions.
- **media:** local asset storage and metadata.
- **video:** timeline creation, rendering and preview.
- **export:** final video package and YouTube metadata.
- **analytics:** future performance tracking.
- **workflow:** persistent jobs, retries, progress and failure handling.

### Provider abstraction

Use interfaces to prevent business logic from depending on a specific vendor:

```java
public interface TextGenerationProvider {
    ScriptResponse generateScript(ScriptRequest request);
}

public interface VoiceGenerationProvider {
    AudioAsset generateVoice(VoiceRequest request);
}

public interface ImageGenerationProvider {
    ImageAsset generateImage(ImageRequest request);
}

public interface PresenterGenerationProvider {
    VideoAsset generatePresenterVideo(PresenterRequest request);
}
```

Implement only the providers required for the MVP. Keep presenter generation optional.

---

## 6. Database Design

Use PostgreSQL with UUID primary keys, foreign keys, UTC timestamps, appropriate indexes and Flyway migrations.

### Core tables

| Table                 | Purpose / important fields                                                                                           |
|-----------------------|----------------------------------------------------------------------------------------------------------------------|
| `users`               | id, email, password_hash, role                                                                                       |
| `channels`            | id, name, channel_url, youtube_channel_id, description, default_language                                             |
| `topics`              | id, title, description, category, difficulty_level, status                                                           |
| `research_sources`    | id, topic_id, title, url, source_type, summary, verification_status                                                  |
| `video_projects`      | id, channel_id, topic_id, title, video_format, target_duration, language, audience_level, visual_style, status       |
| `scripts`             | id, project_id, version, content, word_count, status, approved                                                       |
| `scenes`              | id, script_id, sequence_number, title, narration, duration_seconds, visual_type, visual_prompt, code_snippet, status |
| `assets`              | id, scene_id, asset_type, storage_path, file_name, file_size, mime_type, provider, generation_metadata               |
| `voice_profiles`      | id, name, provider, voice_id, configuration, is_default                                                              |
| `render_jobs`         | id, project_id, status, progress, output_asset_id, error_message, started_at, completed_at                           |
| `publish_records`     | id, project_id, youtube_video_id, status, published_at                                                               |
| `analytics_snapshots` | id, project_id, views, likes, comments, click_through_rate, average_view_duration, captured_at                       |
| `workflow_jobs`       | id, project_id, job_type, status, attempts, idempotency_key, error_message                                           |
| `api_usage`           | id, project_id, provider, operation, input_units, output_units, estimated_cost                                       |
| `prompt_templates`    | id, name, version, template_content, description, active                                                             |

### Database rules

- Store media files on disk, not as large database blobs.
- Store paths and metadata in PostgreSQL.
- Preserve script versions rather than overwriting approved content.
- Track AI provider usage and estimated cost.
- Make jobs retry-safe using idempotency keys.
- Record generation errors for diagnosis.
- Use optimistic locking where concurrent edits are possible.
- Do not build unnecessary user/role complexity for a single-user local MVP.

### Suggested project lifecycle

```text
DRAFT
  -> RESEARCHING
  -> RESEARCH_READY
  -> SCRIPT_GENERATING
  -> SCRIPT_REVIEW
  -> SCRIPT_APPROVED
  -> ASSET_GENERATING
  -> VOICE_GENERATING
  -> READY_TO_RENDER
  -> RENDERING
  -> VIDEO_REVIEW
  -> APPROVED
  -> EXPORTED
```

Also support `FAILED`, `CANCELLED` and `REQUIRES_REVISION`. YouTube scheduling and publishing states are deferred.

---

## 7. REST API Design

Use `/api/v1` as the API prefix. Use DTOs, request validation, consistent error responses, pagination where appropriate
and centralized exception handling.

### Channel APIs

| Method | Endpoint                | Purpose        |
|--------|-------------------------|----------------|
| POST   | `/api/v1/channels`      | Create channel |
| GET    | `/api/v1/channels`      | List channels  |
| GET    | `/api/v1/channels/{id}` | Get channel    |
| PUT    | `/api/v1/channels/{id}` | Update channel |

### Topic and research APIs

| Method | Endpoint                       | Purpose              |
|--------|--------------------------------|----------------------|
| POST   | `/api/v1/topics/generate`      | Generate topic ideas |
| GET    | `/api/v1/topics`               | List topics          |
| GET    | `/api/v1/topics/{id}`          | Get topic            |
| POST   | `/api/v1/topics/{id}/select`   | Select topic         |
| GET    | `/api/v1/topics/{id}/research` | Retrieve research    |

### Project APIs

| Method | Endpoint                | Purpose              |
|--------|-------------------------|----------------------|
| POST   | `/api/v1/projects`      | Create project       |
| GET    | `/api/v1/projects`      | List projects        |
| GET    | `/api/v1/projects/{id}` | Get project          |
| PUT    | `/api/v1/projects/{id}` | Update project       |
| DELETE | `/api/v1/projects/{id}` | Delete draft project |

### Script APIs

| Method | Endpoint                                  | Purpose           |
|--------|-------------------------------------------|-------------------|
| POST   | `/api/v1/projects/{id}/script/generate`   | Generate script   |
| GET    | `/api/v1/projects/{id}/script`            | Retrieve script   |
| PUT    | `/api/v1/projects/{id}/script`            | Edit script       |
| POST   | `/api/v1/projects/{id}/script/approve`    | Approve script    |
| POST   | `/api/v1/projects/{id}/script/regenerate` | Regenerate script |

### Production APIs

| Method | Endpoint                                | Purpose             |
|--------|-----------------------------------------|---------------------|
| POST   | `/api/v1/projects/{id}/assets/generate` | Generate visuals    |
| POST   | `/api/v1/projects/{id}/voice/generate`  | Generate narration  |
| POST   | `/api/v1/projects/{id}/render`          | Start render job    |
| GET    | `/api/v1/render-jobs/{id}`              | Check render status |
| GET    | `/api/v1/projects/{id}/preview`         | Preview final video |
| POST   | `/api/v1/projects/{id}/approve`         | Approve final video |

### Export APIs

| Method | Endpoint                          | Purpose                   |
|--------|-----------------------------------|---------------------------|
| GET    | `/api/v1/projects/{id}/export`    | Export final package      |
| GET    | `/api/v1/projects/{id}/thumbnail` | Retrieve thumbnail        |
| GET    | `/api/v1/projects/{id}/metadata`  | Retrieve YouTube metadata |

Long-running operations must return a job ID. Do not keep an HTTP request open while AI generation or video rendering
runs.

---

## 8. AI Integrations

### OpenAI

Use for:

- Topic ideation.
- Research synthesis.
- Script generation.
- Scene breakdown.
- Visual prompts.
- Titles and descriptions.
- Thumbnail concepts.

Prefer structured output validated against a JSON Schema. Store prompt versions and relevant generation metadata.

### ElevenLabs

Use for:

- English narration.
- Consistent narrator voice.
- Scene-level audio generation.
- Regenerating audio when narration changes.

Keep voice provider and voice ID configurable. An alternative or local text-to-speech provider may be added later.

### Image generation

Use for:

- Thumbnail artwork.
- Conceptual illustrations.
- Supporting backgrounds.
- Technical metaphors.

Do not rely on image models to render code or precise text. Generate code demonstrations and technical diagrams
programmatically.

### AI presenter

Keep presenter generation optional and provider-independent. Do not make a paid avatar service a dependency for the
first working video.

### Research quality

Prioritize authoritative sources, such as official Java, Spring, Angular, PostgreSQL and OpenJDK documentation. Record
source URLs and distinguish verified facts from AI-generated explanations.

---

## 9. Video Production Workflow

The core workflow is:

### Step 1 — Topic selection

The user enters a topic or chooses an AI-generated idea.

Example: `How Java HashMap Works Internally`.

### Step 2 — Research

Research hashing, bucket calculation, collisions, linked lists, tree bins, resizing, load factor and complexity. Save
source references and summaries.

### Step 3 — Script generation

Generate a script with:

- Hook.
- Introduction.
- Main explanation.
- Technical examples.
- Practical use cases.
- Summary and conclusion.

Target approximately 950–1,100 spoken words for an eight-minute video, adjusted for narration speed.

### Step 4 — Scene generation

Each scene should contain:

- Sequence number.
- Title.
- Narration.
- Estimated duration.
- Visual type.
- Visual prompt.
- Code snippet, if applicable.
- Required assets.

Supported visual types: `PRESENTER`, `ANIMATION`, `DIAGRAM`, `CODE_DEMO`, `IMAGE`, `VIDEO_CLIP`.

### Step 5 — Voice generation

Generate audio per scene and save it locally. Store provider, voice, duration and generation metadata.

### Step 6 — Visual generation

Prefer:

- Mermaid or SVG for architecture diagrams.
- Programmatic SVG/HTML/CSS for animations.
- Syntax-highlighted code for demonstrations.
- AI-generated illustrations for supporting visuals.
- Optional AI presenter clips for introductions and conclusions.

### Step 7 — Subtitles

Generate SRT subtitles and synchronize them with narration.

### Step 8 — Rendering

Use FFmpeg to combine scenes, visuals, narration, subtitles, transitions and licensed/original background music. Render
a 1080p MP4.

### Step 9 — Review

Provide full-video and scene-level preview. Allow script, narration and individual asset revisions. Do not require full
regeneration when only one scene changes.

### Step 10 — Export

Produce:

- `final-video.mp4`
- `thumbnail.png`
- `subtitles.srt`
- `title.txt`
- `description.txt`
- `tags.txt`
- `production-metadata.json`

The user will upload the package manually to YouTube in the MVP.

---

## 10. Local Development Setup

Everything runs on the Windows laptop. No public hosting or production cloud is required.

| Component   | Local address / location                      |
|-------------|-----------------------------------------------|
| Angular     | `http://localhost:4200`                       |
| Spring Boot | `http://localhost:8080`                       |
| PostgreSQL  | `localhost:5432`                              |
| Swagger UI  | `http://localhost:8080/swagger-ui/index.html` |
| Workspace   | Local filesystem                              |

Run PostgreSQL using Docker Compose. Run Angular and Spring Boot locally from their development tools. Execute FFmpeg as
a local process.

### Local workspace

```text
workspace/
  projects/
    java-hashmap/
      research/
      scripts/
      scenes/
      audio/
      images/
      subtitles/
      renders/
      thumbnail/
  exports/
    final-videos/
    thumbnails/
```

Use a configurable workspace path. Keep generated media outside source folders and exclude it from Git.

### Environment variables

```text
OPENAI_API_KEY=
ELEVENLABS_API_KEY=
DATABASE_URL=
DATABASE_USERNAME=
DATABASE_PASSWORD=
WORKSPACE_PATH=
```

Never commit real secrets. Provide `.env.example` with placeholders and keep `.env` in `.gitignore`.

---

## 11. Frontend Requirements

Use Angular with a professional dark developer-studio theme.

### Dashboard

- Project counts.
- Drafts and projects in production.
- Items awaiting approval.
- Recent projects.

### Topic Explorer

- Generate and search ideas.
- Filter by category and difficulty.
- Select a topic and create a project.

### Video Studio

- Configure topic, duration, language, audience and visual style.
- Start and monitor production.

### Script Editor

- Edit script.
- Regenerate selected sections.
- Display word count and estimated duration.
- Approve script.

### Scene Editor

- List and reorder scenes.
- Edit narration and visual type.
- Preview and regenerate individual scenes.

### Media Library

- Browse audio, images and rendered assets.
- View metadata and regenerate assets.

### Render Center

- Start rendering.
- Monitor progress and logs.
- Preview and export final video.

### Settings

- Configure AI providers and voice profiles.
- Configure workspace and output paths.
- Configure default video settings and API budgets.

---

## 12. Repository Structure

```text
codecraft-studio/
├── codecraft-studio-backend/
│   ├── src/
│   └── pom.xml
├── codecraft-studio-frontend/
│   ├── src/
│   └── package.json
├── codecraft-video-engine/
│   ├── src/
│   ├── animations/
│   └── templates/
├── infrastructure/
│   └── docker-compose.yml
├── docs/
│   ├── architecture.md
│   ├── database-design.md
│   ├── api-specification.md
│   └── video-production-workflow.md
├── scripts/
├── PLAN.md
├── CLAUDE.md
├── README.md
├── .env.example
└── .gitignore
```

The renderer may initially be implemented as a local Java worker invoking FFmpeg. Avoid introducing another runtime
unless it provides a clear benefit.

---

## 13. AI-Assisted Development Workflow

Use coding agents as assistants, with human review and approval.

### ChatGPT

- Architecture and technical decisions.
- Requirements and implementation plans.
- Database/API design.
- Debugging guidance and code review.

### Claude Code

- Repository inspection.
- Multi-file implementation.
- Terminal commands and tests.
- Refactoring and documentation.

### OpenAI Codex

- Independent implementation review.
- Alternative approaches.
- Bug and security review.
- Test suggestions.

Maintain `CLAUDE.md` for coding-agent instructions: project overview, package conventions, coding standards, test
commands, security rules and architecture constraints.

Do not let agents commit secrets, perform destructive operations or make unreviewed architectural changes. Use Git
branches or small commits for meaningful changes.

---

## 14. Development Milestones

### Milestone 1 — Foundation

- [ ] Create repository and initial project structure.
- [ ] Initialize Spring Boot backend.
- [ ] Initialize Angular frontend.
- [ ] Configure PostgreSQL and Docker Compose.
- [ ] Configure Flyway.
- [ ] Implement channel management.
- [ ] Implement video project management.
- [ ] Create dashboard.

**Deliverable:** A working local application to create and manage video projects.

### Milestone 2 — AI Content Engine

- [ ] Integrate OpenAI.
- [ ] Implement topic generation.
- [ ] Implement research/source management.
- [ ] Implement script generation.
- [ ] Implement structured scene generation.
- [ ] Implement script editing and approval.

**Deliverable:** A reviewed, structured educational script.

### Milestone 3 — Media Generation

- [ ] Integrate voice provider.
- [ ] Generate scene-level narration.
- [ ] Generate supporting images.
- [ ] Implement code visualizations.
- [ ] Implement diagrams and animations.
- [ ] Implement local asset storage.
- [ ] Implement asset regeneration.

**Deliverable:** All required scene assets stored locally.

### Milestone 4 — Video Rendering

- [ ] Integrate FFmpeg.
- [ ] Implement scene composition.
- [ ] Synchronize audio and visuals.
- [ ] Generate subtitles.
- [ ] Add transitions and licensed/original music.
- [ ] Generate thumbnail.
- [ ] Render final video.
- [ ] Implement preview.

**Deliverable:** A complete locally rendered MP4.

### Milestone 5 — Publishing Preparation

- [ ] Generate title and description.
- [ ] Generate tags and hashtags.
- [ ] Prepare thumbnail and subtitles.
- [ ] Generate export package.

**Deliverable:** A package ready for manual YouTube upload.

### Milestone 6 — Optional YouTube Integration

Only after local production is reliable:

- Google OAuth.
- YouTube Data API.
- Video and thumbnail upload.
- Metadata management.
- Scheduling and publishing status.

### Milestone 7 — Analytics and Optimization

Future:

- YouTube Analytics integration.
- Views, CTR and retention tracking.
- AI-assisted topic recommendations.
- Content calendar.
- Production cost analysis.
- Shorts generation from long-form videos.

---

## 15. First MVP Video

**Title:** How Java HashMap Works Internally

Configuration:

- 8–10 minutes.
- English.
- Long-form, 16:9.
- Animated + optional AI presenter.
- 1080p.

Suggested content:

1. Introduction.
2. What is HashMap?
3. Hashing.
4. Bucket calculation.
5. Collision handling.
6. Linked-list implementation.
7. Treeification.
8. Resizing.
9. Time complexity.
10. Practical Java example.
11. Summary.

Verify technical claims against official Java documentation and relevant OpenJDK implementation sources. Compile and
test code examples before including them in the final video.

This video validates the entire production pipeline.

---

## 16. Cost Management

The application is local-first. No paid hosting, cloud database, cloud storage, Pub/Sub or production infrastructure is
required for the MVP.

Free/local components:

- Angular, Spring Boot, PostgreSQL, Docker, FFmpeg, Mermaid, local filesystem and manual YouTube upload.

Potential paid usage:

- OpenAI API.
- Voice generation.
- Image generation.
- Optional AI presenter.

Initial planning budget: approximately ₹1,500–₹3,000 per month, subject to actual API usage and provider pricing.

Track usage and estimated cost by project and generation operation. Add configurable limits before enabling bulk
generation.

---

## 17. Engineering Standards

### Backend

- Follow SOLID and clear module boundaries.
- Use constructor injection.
- Keep controllers thin.
- Use DTOs and request validation.
- Centralize exception handling.
- Use Flyway migrations.
- Write unit and integration tests.
- Keep rendering out of request threads.

### Frontend

- Use Angular standalone components.
- Organize by feature.
- Use typed models and services.
- Provide loading, empty and error states.
- Keep API communication out of components where practical.

### Reliability

- Persist workflow jobs.
- Use bounded workers.
- Implement retries and idempotency.
- Preserve errors and logs.
- Support cancellation where practical.
- Avoid regenerating successful assets unnecessarily.

### Security and content quality

- Keep API keys out of source control and browser code.
- Validate file paths and generated assets.
- Use licensed or original media.
- Verify technical claims and compile code examples.
- Review scripts and final videos before publishing.

### Hardware constraints

- Target Windows with 16 GB RAM.
- Use external AI APIs rather than running large local language models.
- Use bounded FFmpeg resource consumption.
- Keep the laptop usable during rendering.

---

## 18. MVP Definition of Done

The MVP is complete when:

- [ ] Angular runs locally.
- [ ] Spring Boot runs locally.
- [ ] PostgreSQL runs locally through Docker.
- [ ] A video project can be created.
- [ ] A topic can be researched.
- [ ] A structured script can be generated.
- [ ] The script can be edited and approved.
- [ ] Scenes can be generated and edited.
- [ ] Narration can be generated.
- [ ] Technical visuals and code demonstrations can be created.
- [ ] FFmpeg can render the final video.
- [ ] Subtitles and thumbnail are generated.
- [ ] The final video can be previewed and exported.
- [ ] The process works without cloud hosting.

---

## 19. Long-Term Vision

Potential future enhancements:

- Automated topic discovery.
- Multiple channels and narrator profiles.
- AI presenter integration.
- Shorts generation from long-form videos.
- Automatic chapters and captions.
- YouTube publishing integration.
- Analytics and performance feedback.
- Content calendar.
- Multiple language support.
- Additional educational domains.

Do not implement these ahead of the core MVP unless a specific need arises.

---

## 20. Final Development Principles

1. **Local-first:** Do not introduce cloud infrastructure unless explicitly required.
2. **Quality-first:** One excellent video is more valuable than many low-quality videos.
3. **Modular design:** Separate responsibilities without overengineering.
4. **Provider-independent:** AI vendors should be replaceable.
5. **Human approval:** Scripts and final videos must be reviewable.
6. **Cost-conscious:** Track and control API usage.
7. **Reusable production:** Regenerate individual scenes when possible.
8. **Technical accuracy:** Verify engineering explanations and code.
9. **Maintainability:** Follow clean coding and testing practices.
10. **Incremental delivery:** Complete one milestone before moving to the next.

**Immediate goal:** Build a reliable local application that can turn “How Java HashMap Works Internally” into a
technically accurate, polished, ready-to-upload educational video for Algo Craft by Aniket.
