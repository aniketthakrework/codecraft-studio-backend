# CodeCraft Studio — Backend

Spring Boot API for CodeCraft Studio, the local video-production tool behind **Algo Craft by Aniket**.
See [PLAN.md](PLAN.md) for the full roadmap.

## Status

Milestones 1 (Foundation) and 2 (AI content engine) complete — background jobs, the AI provider layer, topic
ideas, grounded research, script generation and scene planning. Milestone 3 (media generation) complete;
Milestone 4 (rendering) and Milestone 5 (publishing preparation) complete — a topic goes all the way to an
export package ready for manual YouTube upload.

| Area      | Endpoints                                                                                                    |
|-----------|--------------------------------------------------------------------------------------------------------------|
| Channels  | `POST/GET /api/v1/channels`, `GET/PUT /api/v1/channels/{id}`                                                 |
| Projects  | `POST/GET /api/v1/projects` (filters: `status`, `channelId`, paging), `GET/PUT/DELETE /api/v1/projects/{id}` |
| Dashboard | `GET /api/v1/dashboard` — counts by lifecycle bucket + 5 most recent projects                                |
| Topics    | `POST /api/v1/topics/generate` (job; optional `Idempotency-Key` header), `GET /api/v1/topics` (filters: `category`, `difficulty`, `status`, `q`), `GET/POST /api/v1/topics[/{id}]`, `POST …/{id}/select[?channelId=]` (creates a project), `POST …/{id}/archive`, `POST …/{id}/restore` |
| Research  | `POST /api/v1/projects/{id}/research` (job), `GET …/research`, `POST …/research/sources`, `DELETE …/research/sources/{sourceId}`, `PATCH …/research/facts/{factId}` (verify/reject) |
| Script    | `POST /api/v1/projects/{id}/script/generate` (job; optional body `{instructions}`), `POST …/script/regenerate` (job; `{sectionIndex?, instructions?}` — with `sectionIndex` only that section is rewritten), `GET …/script`, `PUT …/script` (edit, needs `version`), `POST …/script/approve` (`{version}`), `GET …/script/versions/{n}`, `POST …/script/versions/{n}/restore` |
| Scenes    | `POST /api/v1/projects/{id}/scenes/generate` (job; plans all scenes from the approved script), `GET …/scenes`, `PUT …/scenes/{sceneId}` (edit, needs `version`), `PUT …/scenes/order` (`{sceneIds}`), `DELETE …/scenes/{sceneId}`, `POST …/scenes/{sceneId}/regenerate` (job; re-plans that scene's visual) |
| Narration | `POST /api/v1/projects/{id}/voice/generate` (job; `{voiceProfileId?, sceneIds?, force?}` — by default only scenes without up-to-date audio), `GET …/voice`, `POST …/scenes/{sceneId}/voice` (job; one scene) |
| Visuals   | `POST /api/v1/projects/{id}/assets/generate` (job; `{sceneIds?, force?}`), `GET …/visuals`, `POST …/scenes/{sceneId}/visual` (job; one scene) |
| Render    | `POST /api/v1/projects/{id}/render` (job), `GET …/render` (alias `…/preview`: readiness checklist + current video), `POST …/approve` (approve the video) |
| Music     | `POST /api/v1/projects/{id}/music` (multipart `file`, optional `license`, `volume`), `GET/PATCH/DELETE …/music` |
| Thumbnail | `GET /api/v1/projects/{id}/thumbnail` (current + frames to feature), `POST …/thumbnail` (`{text, frameAssetId?}`) |
| Publish   | `POST /api/v1/projects/{id}/metadata/generate` (job), `GET/PUT …/metadata` (title, description, tags, hashtags + chapters and the assembled description), `POST …/export` (job), `GET …/export` (checklist + latest package), `GET …/export/files/{name}` |
| Voices    | `GET/POST /api/v1/voice-profiles`, `PUT/DELETE /api/v1/voice-profiles/{id}` |
| Assets    | `GET /api/v1/assets/{id}/content` (streams the file; supports Range), `GET …/{id}/subtitles.vtt` (SRT as WebVTT) |
| Jobs      | `GET /api/v1/jobs` (filters: `projectId`, `status`), `GET /api/v1/jobs/{id}`, `POST …/{id}/cancel`, `POST …/{id}/retry` |
| AI        | `POST /api/v1/ai/health-check` (queues a test job), `GET /api/v1/ai/usage` (month spend vs budget)          |
| Ops       | `GET /actuator/health`, Swagger UI at `/swagger-ui.html`                                                     |

The channel *Algo Craft by Aniket* is seeded by migration `V2`.

## AI providers

By default the app uses an offline **fake** provider that returns canned JSON from `src/main/resources/fake-ai/` —
no key, no cost. To use OpenAI, set in `.env` / your run configuration:

```
AI_TEXT_PROVIDER=openai
OPENAI_API_KEY=sk-...
OPENAI_MODEL=<model id>
OPENAI_INPUT_PRICE_PER_MILLION=<USD per 1M input tokens for that model>
OPENAI_OUTPUT_PRICE_PER_MILLION=<USD per 1M output tokens>
AI_MONTHLY_BUDGET_INR=2000
```

The app reads `.env` from the project folder (same file Docker Compose uses), or set the variables in your run
configuration. Then `POST /api/v1/ai/health-check` and poll the returned job to confirm the setup.

## Grounded research

A research run (1) asks the AI for authoritative pages on an allow-list (`codecraft.research.allowed-domains`:
Oracle docs, OpenJDK, Spring, Angular, PostgreSQL, MDN, …), (2) downloads them (public hosts only, max 3
redirects, readable text extracted with jsoup), and (3) has the AI write a brief **only from the downloaded
text**, citing each fact's source. Facts stay *pending* until you verify or reject them; re-running replaces only
pending facts. With `AI_TEXT_PROVIDER=fake`, canned pages from `src/main/resources/fake-web/` are used
(`RESEARCH_FETCHER=auto`), so everything works offline. Every call is recorded with
token counts and estimated cost; once the month's spend reaches the budget, new AI jobs fail with a clear message.

## Scripts

A script is written **only from the facts you verified** in research: the AI receives them as `F1…Fn` and
cites them per section; citations of anything else are dropped. Every change is a new version — AI output and
approved scripts are never overwritten (only a hand-edited draft is saved in place), and any version can be
restored. Generating moves the project to `SCRIPT_GENERATING`, then `SCRIPT_REVIEW`; approving moves it to
`SCRIPT_APPROVED`, and editing an approved script sends it back to review. Word targets use
`SCRIPT_WORDS_PER_MINUTE` (default 130, so a 9-minute video targets ~1,170 words).

## Scenes

Once a script version is approved, a scene job splits it into scenes (about 15–60 seconds each), copying the
narration word for word and choosing a visual type per scene: `PRESENTER`, `ANIMATION`, `DIAGRAM`, `CODE_DEMO`
(with a code snippet), `IMAGE` or `VIDEO_CLIP`. Code and precise text are never given to image or video visuals.
Scenes can be edited, reordered, deleted, and re-planned one at a time (the narration is kept). Durations are
estimated from the narration until real audio exists. If the script gets a newer version, the scenes are flagged
`stale` until you re-plan.

## Narration

Each scene's narration is spoken by the configured voice provider and saved under
`WORKSPACE_PATH/projects/<projectId>/audio/`, with its real duration and per-word timings (for subtitles later).
Audio is marked out of date when the scene's narration or the voice profile changes, and "Narrate" only
regenerates those scenes. Regenerating replaces the file; re-planning or deleting scenes removes their files.

By default `VOICE_PROVIDER=fake` writes placeholder WAV files (soft tones paced like speech) — free and offline.
For real narration with ElevenLabs:

```
VOICE_PROVIDER=elevenlabs
ELEVENLABS_API_KEY=...
ELEVENLABS_VOICE_ID=<voice id from the ElevenLabs voice library>   # or set it on a voice profile
ELEVENLABS_PRICE_PER_1K_CHARS=<USD per 1,000 characters on your plan>
```

Voice usage counts towards the same monthly budget as text generation.

## Visuals

Every scene gets 1920×1080 PNG frames under `WORKSPACE_PATH/projects/<projectId>/images/`, made according to
its visual type:

| Type | How it is made |
|---|---|
| Code demo | Syntax-highlighted code card drawn locally (Java2D) — free |
| Diagram | The text AI writes SVG (`visual.diagram`), rendered with Apache Batik |
| Animation | The text AI writes 2–4 SVG keyframes (`visual.animation`), each rendered; Milestone 4 cross-fades them |
| Image | Image provider: `fake` abstract art by default, or `IMAGE_PROVIDER=openai` (OpenAI Images, needs `OPENAI_API_KEY` and `OPENAI_IMAGE_PRICE_USD`) |
| Presenter / video clip | Title-card placeholder (presenter clips are optional in the plan) |

AI-written SVG is untrusted: it is parsed without DOCTYPEs, stripped of scripts, embedded content, event
handlers and external references, and rendered with external resources disabled. Visuals go out of date when
a scene's type, description, title or code changes.

## Rendering

When the script is approved and every scene has up-to-date narration and visuals, a render job builds the video
with FFmpeg: each scene becomes a segment (its frames over its narration plus a short pause, animation frames
cross-faded at their timings), then the segments are joined without re-encoding and an SRT built from the word
timings is added as a subtitle track. Output: 1080p30 H.264/AAC MP4 under
`WORKSPACE_PATH/projects/<projectId>/renders/` and the SRT under `subtitles/`. FFmpeg runs as a local process
with `RENDER_THREADS` threads (default 2), a timeout, and is killed if the job is cancelled. The project moves to
`RENDERING`, then `VIDEO_REVIEW`; approving moves it to `APPROVED`. Scenes fade through black
(`codecraft.render.scene-fade-seconds`, 0 = hard cuts). If the project has background music (uploaded by you — only
tracks you own or are licensed to use), it is looped, faded in/out and mixed under the narration with a sidechain
compressor so it dips while the narrator speaks. A render is marked out of date when narration, visuals or the
music change.

The 1280×720 thumbnail is drawn locally from a headline and a featured scene frame.

## Publishing

The AI writes 3–5 title options, a short description, tags and hashtags (`publish.metadata`). The full description
adds chapters computed from the real scene timings (one per script section, following YouTube's rules: first at
0:00, at least 3, each ≥ 10 s), a Sources list from the pages behind verified facts, and the hashtags. Everything is
editable; YouTube's limits are checked (title 100, description 5,000, tags 500 characters).

Exporting (approved, current video + thumbnail + metadata) writes `WORKSPACE_PATH/exports/<slug>-<timestamp>/`:
`final-video.mp4`, `thumbnail.png`, `subtitles.srt`, `title.txt`, `description.txt`, `tags.txt` (comma-separated)
and `production-metadata.json` (script, video, scenes, voice, music license, chapters, sources, AI cost). The
project becomes `EXPORTED` and is locked against further edits; exporting again is allowed.

## Prerequisites

- JDK 21+ (Maven comes via the wrapper)
- Docker Desktop (for PostgreSQL and integration tests)
- FFmpeg for rendering (`winget install Gyan.FFmpeg`, or unzip a build to `%LOCALAPPDATA%\Programs\ffmpeg`); found on
  PATH, in that folder, or via `FFMPEG_PATH`

## Run locally

```powershell
copy .env.example .env          # fill in values
docker compose up -d            # PostgreSQL on localhost:5432
.\mvnw.cmd spring-boot:run      # API on http://localhost:8080
```

Database defaults (`codecraft` / `codecraft` / `codecraft`) match `docker-compose.yml`; override with
`DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`. Media workspace defaults to `~/codecraft-workspace`
(override with `WORKSPACE_PATH`).

## Test

```powershell
.\mvnw.cmd test
```

Testcontainers integration tests are skipped automatically when Docker is not available.

## Example

```powershell
curl -X POST http://localhost:8080/api/v1/projects -H "Content-Type: application/json" `
  -d '{"channelId":"3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11","title":"How Java HashMap Works Internally"}'
```
