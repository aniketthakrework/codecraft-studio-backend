# CLAUDE.md — CodeCraft Studio backend

Local-first AI-assisted video production backend. Full product plan: `PLAN.md` (source of truth for scope and
milestones).

## Stack

- Java 21 (compiled with `release 21`; local JDK may be newer), Spring Boot 4.1.x, Maven wrapper
- PostgreSQL 17 via `docker-compose.yml`, Flyway migrations, Spring Data JPA (`ddl-auto=validate`)
- springdoc-openapi 3.x → Swagger UI at `http://localhost:8080/swagger-ui.html`
- Tests: JUnit 5, Mockito, `@WebMvcTest`, Testcontainers (skipped automatically without Docker)

## Commands

```
.\mvnw.cmd test                 # unit + slice tests (integration tests need Docker)
.\mvnw.cmd spring-boot:run      # needs PostgreSQL running
docker compose up -d            # start PostgreSQL
```

## Package layout (`com.algocraft.codecraft`) — layered

- `controller` — REST controllers only (thin; delegate to services)
- `service` — business logic and transactions
- `repository` — Spring Data JPA repositories
- `model` — JPA entities (`BaseEntity`: UUID id, `@Version`, UTC `created_at`/`updated_at`)
- `model.enums` — domain enums (`ProjectStatus`, `VideoFormat`, `AudienceLevel`, …)
- `dto.request` / `dto.response` — API records; `PageResponse` is the pagination shape
- `exception` — `ResourceNotFoundException` (404), `ConflictException` (409); `GlobalExceptionHandler` returns RFC 9457
  `ProblemDetail`
- `config` — `CodecraftProperties` (`codecraft.*`), `JobProperties` (`codecraft.jobs.*`), `AiProperties`
  (`codecraft.ai.*`), `AiConfig` (selects the text provider), CORS, OpenAPI, workspace initializer
- `service.job` — background jobs: `WorkflowJobService` (enqueue/cancel/retry), `JobWorker` (polls + bounded pool),
  `JobHandler` implementations (one per `JobType`); `repository.JobStore` does SQL claiming (`SKIP LOCKED`)
- `service.ai` — `AiTextService` (the only entry point for AI text), `TextGenerationProvider` (`OpenAi…`, `Fake…`),
  `PromptTemplateService` (`{{var}}` templates from `prompt_templates`), `AiUsageService` (usage + monthly budget)
- `service.research` — `SourcePolicy` (AI allow-list + public-host check against SSRF), `WebPageFetcher`
  (`HttpWebPageFetcher` with manual redirect checks and jsoup extraction, `FakeWebPageFetcher` from
  `fake-web/pages.json`); `service.ResearchService` owns sources/facts; `service.job.ResearchJobHandler` runs
  plan → fetch → brief
- Scripts: `model.Script` (one row per version; sections as JSON `ScriptSection` records), `service.ScriptService`
  (versions, edit/approve/restore rules), `service.job.ScriptJobHandler` (`script.generate` / `script.section`)
- Scenes: `model.Scene` (planned from one script version; `Scene.Visual` groups the on-screen fields),
  `service.SceneService` (plan only from an approved script, edit/reorder/delete), `service.job.SceneJobHandler`
  (`scene.plan` for all scenes, `scene.visual` for one scene — narration is never changed by the AI)
- Narration: `service.voice` (`VoiceGenerationProvider` — `Fake…` writes placeholder WAVs, `ElevenLabs…` uses the
  with-timestamps endpoint), `service.NarrationService` (stale detection by fingerprint, saving audio),
  `service.VoiceProfileService`, `service.job.NarrationJobHandler` (one scene at a time)
- Media files: `service.media.WorkspaceStorage` (paths relative to `WORKSPACE_PATH`, atomic writes, deletes after
  commit, removes new files on rollback); `model.Asset` is one current file per scene and type
- Visuals: `service.visual` (`CardRenderer` Java2D code/title cards, `SvgSanitizer` + `SvgRasterizer` (Batik) for
  AI SVG, `ImageGenerationProvider` fake/OpenAI, `VisualStyleGuide` palette), `service.VisualService`,
  `service.job.VisualJobHandler`; frames are `VISUAL_FRAME` assets ordered by `part_index`
- Rendering: `service.render` (`FfmpegLocator`, `FfmpegRunner` — no shell, log file, timeout, kill on cancel;
  `RenderCommands` builds argument lists incl. the xfade timeline; `SubtitleBuilder` makes SRT), `service.RenderService`
  (checklist, fingerprint, saving MP4/SRT), `service.job.RenderJobHandler` (scratch folder per job, always removed)
- Music and thumbnail: `service.MusicService` (upload validated with FFmpeg, volume/license in asset metadata),
  `service.ThumbnailService` + `CardRenderer.thumbnail` (synchronous: well under a second)
- Publishing: `service.PublishingService` (metadata, chapters from scene timings, sources, full description),
  `service.ExportService` + `service.job.ExportJobHandler` (package folder under `exports/`, removed on failure),
  `service.job.MetadataJobHandler` (`publish.metadata`)
- New features (research, script, scene, ai, video, export, workflow) add classes to these layers.
  When a layer grows large, group it with a nested feature package (e.g. `service.ai`, `model.script`).
- Tests mirror the main package structure.

## Conventions

- Constructor injection; thin controllers; services are `@Transactional(readOnly = true)` with write methods overriding.
  Any method that writes — including one that only calls another service's write method, such as
  `WorkflowJobService.enqueue` — needs its own `@Transactional`, otherwise the inner call joins the read-only
  transaction and PostgreSQL rejects the insert.
- DTOs are records with Bean Validation; entities never leave the service layer.
- Updates carry `version` for optimistic locking (`ConflictException.requireVersion`).
- Business rules live on the entity (e.g. `VideoProject.assertDeletable`).
- Schema changes only via new Flyway migration `V<n>__description.sql`; never edit an applied migration.
- Spring Boot 4 / Spring Data 4 package moves: `PropertyReferenceException` → `org.springframework.data.core`;
  `@WebMvcTest` → `org.springframework.boot.webmvc.test.autoconfigure`; use `@MockitoBean`.
- Long-running work (AI generation, rendering) must return a job id — never block a request thread.

## Background jobs and AI

- Adding a job: new `JobType` value + a `@Component` `JobHandler`; the endpoint calls
  `WorkflowJobService.enqueue(...)` and returns `202 Accepted` with the job (pass an idempotency key for
  user-triggered generation). Handlers must be safe to re-run; report progress via `JobContext.progress`.
- Throw `NonRetryableException` (or `AiConfigurationException` / `BudgetExceededException`) for permanent failures;
  any other exception is retried with exponential backoff up to `max_attempts`.
- AI calls go through `AiTextService.generate(AiRequest)` only: it checks the budget, records `api_usage`, parses
  and Bean-Validates the JSON into a record. Never call a provider directly.
- Every AI operation needs: an operation name (e.g. `topic.generate`), a prompt template row added by Flyway
  migration (new revision = new row with `version + 1`, flip `active`), a strict JSON schema (all properties
  `required`, `additionalProperties: false`), and a canned `src/main/resources/fake-ai/<operation>.json`.
- State set when a job is requested (e.g. project → RESEARCHING) must be undone on failure/cancel: listen for
  `JobFinishedEvent` (published by `WorkflowJobService` for every terminal transition, including cancelling a
  queued job) — see `ResearchService.onJobFinished`.
- Never let the AI cite what it was not given: grounded features pass fetched text with ids (`[S1]`) and map
  the returned refs back to stored sources; unknown refs become uncited "AI explanations".
- Scripts are generated only from VERIFIED facts (given as `F1…Fn`); unknown fact refs are dropped. Never overwrite
  AI output or an approved version — create a new `Script` version (only an EDITED draft changes in place).
- Write generated files only through `WorkspaceStorage`; delete them with `deleteAfterCommit`. Before deleting
  scenes, call `AssetService.deleteForScenes` (the database cascades rows but cannot delete files).
- Voice providers follow the same rules as text: budget check (`AiUsageService.assertWithinBudget`), usage record
  (`recordSpeech`), `fake` by default; ElevenLabs needs `ELEVENLABS_API_KEY` and a price to start.
- AI-written SVG always goes through `SvgSanitizer` before rendering (no DOCTYPE, scripts, embeds, handlers or
  external references). Never let an image model draw code, numbers or precise text (PLAN.md).
- FFmpeg is called only through `FfmpegRunner` with argument lists (never a shell string). Tests that need it use
  `assumeThat(ffmpeg).isPresent()` and render at a small size.
- Default provider is `fake` (offline, free); tests always use it. Real OpenAI needs `AI_TEXT_PROVIDER=openai`,
  `OPENAI_API_KEY`, `OPENAI_MODEL` and both token prices — the app refuses to start without them.

## Rules

- Never commit secrets; `.env` and `config/application-local.yml` are git-ignored.
- Generated media goes in `WORKSPACE_PATH`, never in the source tree.
- No cloud services or new runtimes without an explicit requirement.
