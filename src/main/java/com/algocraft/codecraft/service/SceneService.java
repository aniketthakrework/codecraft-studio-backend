package com.algocraft.codecraft.service;

import com.algocraft.codecraft.config.ScriptProperties;
import com.algocraft.codecraft.dto.ai.ScenePlan;
import com.algocraft.codecraft.dto.ai.SceneVisualDraft;
import com.algocraft.codecraft.dto.request.GenerateScenesRequest;
import com.algocraft.codecraft.dto.request.ReorderScenesRequest;
import com.algocraft.codecraft.dto.request.UpdateSceneRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ScenesResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scenes for a project: planned by the AI from the approved script, then edited, reordered and
 * re-planned one at a time. The {@code SceneJobHandler} calls the AI; this service owns the rules.
 */
@Service
@Transactional(readOnly = true)
public class SceneService {

  private final VideoProjectRepository projects;
  private final ScriptRepository scripts;
  private final SceneRepository scenes;
  private final ChannelRepository channels;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final ScriptProperties properties;
  private final AssetService assets;

  public SceneService(
      VideoProjectRepository projects,
      ScriptRepository scripts,
      SceneRepository scenes,
      ChannelRepository channels,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      ScriptProperties properties,
      AssetService assets) {
    this.projects = projects;
    this.scripts = scripts;
    this.scenes = scenes;
    this.channels = channels;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.properties = properties;
    this.assets = assets;
  }

  // ---------------------------------------------------------------- API

  /** Plans every scene from the approved script, replacing the current scenes. */
  @Transactional
  public JobResponse requestPlan(
      UUID projectId, GenerateScenesRequest request, String idempotencyKey) {
    Optional<JobResponse> repeat = repeated(idempotencyKey);
    if (repeat.isPresent()) {
      return repeat.get();
    }
    requireProject(projectId);
    String blocked = planBlockedReason(projectId);
    if (blocked != null) {
      throw new ConflictException(blocked);
    }
    Map<String, Object> payload = new HashMap<>();
    String instructions = request == null ? null : blankToNull(request.instructions());
    if (instructions != null) {
      payload.put("instructions", instructions);
    }
    return jobs.enqueue(JobType.SCENE_GENERATION, projectId, payload, idempotencyKey);
  }

  /** Re-plans one scene's visuals; its narration is kept. */
  @Transactional
  public JobResponse requestReplan(
      UUID projectId, UUID sceneId, GenerateScenesRequest request, String idempotencyKey) {
    Optional<JobResponse> repeat = repeated(idempotencyKey);
    if (repeat.isPresent()) {
      return repeat.get();
    }
    requireScene(projectId, sceneId);
    if (activeJob(projectId).isPresent()) {
      throw new ConflictException("Scenes are already being generated for this project");
    }
    Map<String, Object> payload = new HashMap<>();
    payload.put("sceneId", sceneId.toString());
    String instructions = request == null ? null : blankToNull(request.instructions());
    if (instructions != null) {
      payload.put("instructions", instructions);
    }
    return jobs.enqueue(JobType.SCENE_GENERATION, projectId, payload, idempotencyKey);
  }

  public ScenesResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    Script script = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId).orElse(null);
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    Integer fromVersion =
        list.isEmpty()
            ? null
            : scripts.findById(list.getFirst().getScriptId()).map(Script::getVersionNumber).orElse(null);
    boolean stale =
        !list.isEmpty()
            && (script == null || !list.getFirst().getScriptId().equals(script.getId()));
    return new ScenesResponse(
        projectId,
        project.getStatus(),
        activeJob(projectId).map(WorkflowJob::getId).orElse(null),
        script == null ? null : script.getVersionNumber(),
        script != null && script.isApproved(),
        script == null ? 0 : script.getWordCount(),
        fromVersion,
        stale,
        planBlockedReason(projectId),
        project.getTargetDurationSeconds(),
        list.stream().mapToInt(Scene::getDurationSeconds).sum(),
        list.stream().mapToInt(Scene::wordCount).sum(),
        list.stream().map(ScenesResponse.SceneView::from).toList());
  }

  @Transactional
  public ScenesResponse.SceneView update(UUID projectId, UUID sceneId, UpdateSceneRequest request) {
    Scene scene = requireScene(projectId, sceneId);
    ConflictException.requireVersion(request.version(), scene.getVersion(), "Scene");
    scene.edit(
        request.narration(),
        new Scene.Visual(
            request.title(),
            request.visualType(),
            request.visualPrompt(),
            request.codeSnippet(),
            request.codeLanguage(),
            request.requiredAssets()),
        properties.wordsPerMinute());
    return ScenesResponse.SceneView.from(scenes.saveAndFlush(scene));
  }

  @Transactional
  public ScenesResponse reorder(UUID projectId, ReorderScenesRequest request) {
    requireProject(projectId);
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    Map<UUID, Scene> byId = new HashMap<>();
    list.forEach(s -> byId.put(s.getId(), s));
    if (request.sceneIds().size() != list.size()
        || !byId.keySet().equals(new HashSet<>(request.sceneIds()))) {
      throw new BadRequestException("Send every scene of the project exactly once");
    }
    for (int i = 0; i < request.sceneIds().size(); i++) {
      byId.get(request.sceneIds().get(i)).moveTo(i + 1);
    }
    scenes.flush();
    return get(projectId);
  }

  @Transactional
  public void delete(UUID projectId, UUID sceneId) {
    Scene scene = requireScene(projectId, sceneId);
    assets.deleteForScenes(List.of(sceneId));
    scenes.delete(scene);
    scenes.flush();
    renumber(projectId);
  }

  // ---------------------------------------------------------------- used by SceneJobHandler

  @Transactional
  public PlanInput beginPlan(UUID projectId) {
    VideoProject project = requireProject(projectId);
    Script script =
        scripts
            .findFirstByProjectIdOrderByVersionNumberDesc(projectId)
            .filter(Script::isApproved)
            .orElseThrow(
                () -> new NonRetryableException("The current script version is not approved"));
    return new PlanInput(
        common(project), script.getId(), script.getTitle(), script.getSections(), script.getWordCount());
  }

  /** Replaces the project's scenes with the plan. Safe to call again for the same job. */
  @Transactional
  public SavedPlan savePlan(UUID projectId, UUID jobId, UUID scriptId, ScenePlan plan, int sections) {
    if (jobId != null && scenes.existsByGenerationJobId(jobId)) {
      List<Scene> existing = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
      return summary(existing);
    }
    assets.deleteForScenes(
        scenes.findByProjectIdOrderBySequenceNumberAsc(projectId).stream().map(Scene::getId).toList());
    scenes.deleteByProject(projectId);
    List<Scene> created = new ArrayList<>();
    int n = 1;
    for (ScenePlan.Scene s : plan.scenes()) {
      Integer section =
          s.sectionIndex() != null && s.sectionIndex() >= 1 && s.sectionIndex() <= sections
              ? s.sectionIndex() - 1
              : null;
      created.add(
          new Scene(
              projectId,
              scriptId,
              n++,
              section,
              s.narration(),
              new Scene.Visual(
                  s.title(),
                  s.visualType(),
                  s.visualPrompt(),
                  s.codeSnippet(),
                  s.codeLanguage(),
                  s.requiredAssets()),
              jobId,
              properties.wordsPerMinute()));
    }
    scenes.saveAllAndFlush(created);
    return summary(created);
  }

  public SceneInput beginReplan(UUID projectId, UUID sceneId) {
    VideoProject project = requireProject(projectId);
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    int index = -1;
    for (int i = 0; i < list.size(); i++) {
      if (list.get(i).getId().equals(sceneId)) {
        index = i;
      }
    }
    if (index < 0) {
      throw new NonRetryableException("The scene no longer exists");
    }
    Scene scene = list.get(index);
    return new SceneInput(
        common(project),
        scene.getSequenceNumber(),
        list.size(),
        scene.getTitle(),
        scene.getNarration(),
        scene.getVisualType().name(),
        scene.getVisualPrompt(),
        index > 0 ? list.get(index - 1).getNarration() : null,
        index < list.size() - 1 ? list.get(index + 1).getNarration() : null);
  }

  @Transactional
  public void saveVisual(UUID projectId, UUID sceneId, UUID jobId, SceneVisualDraft draft) {
    Scene scene =
        scenes
            .findByIdAndProjectId(sceneId, projectId)
            .orElseThrow(() -> new NonRetryableException("The scene no longer exists"));
    scene.replanVisual(
        new Scene.Visual(
            draft.title(),
            draft.visualType(),
            draft.visualPrompt(),
            draft.codeSnippet(),
            draft.codeLanguage(),
            draft.requiredAssets()),
        jobId);
    scenes.saveAndFlush(scene);
  }

  // ---------------------------------------------------------------- types & helpers

  public record Common(
      String title,
      String audience,
      String videoFormat,
      String visualStyle,
      String channelName,
      int targetSeconds,
      int wordsPerMinute) {}

  public record PlanInput(
      Common project,
      UUID scriptId,
      String scriptTitle,
      List<ScriptSection> sections,
      int scriptWordCount) {}

  public record SceneInput(
      Common project,
      int sequenceNumber,
      int sceneCount,
      String title,
      String narration,
      String visualType,
      String visualPrompt,
      String previousNarration,
      String nextNarration) {}

  public record SavedPlan(int scenes, int totalSeconds, int sceneWords) {}

  /** Why a plan cannot be started now, or null when it can. */
  private String planBlockedReason(UUID projectId) {
    Optional<Script> script = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId);
    if (script.isEmpty()) {
      return "Write and approve a script before planning scenes";
    }
    if (!script.get().isApproved()) {
      return "Approve script version %d before planning scenes"
          .formatted(script.get().getVersionNumber());
    }
    if (activeJob(projectId).isPresent()) {
      return "Scenes are already being generated for this project";
    }
    return null;
  }

  private Optional<WorkflowJob> activeJob(UUID projectId) {
    return jobRepository.findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
        projectId, JobType.SCENE_GENERATION, EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING));
  }

  private Optional<JobResponse> repeated(String idempotencyKey) {
    return idempotencyKey == null
        ? Optional.empty()
        : jobRepository.findByIdempotencyKey(idempotencyKey).map(JobResponse::from);
  }

  private Common common(VideoProject project) {
    return new Common(
        project.getTitle(),
        project.getAudienceLevel().name(),
        project.getVideoFormat().name(),
        project.getVisualStyle().name(),
        channels.findById(project.getChannelId()).map(Channel::getName).orElse(""),
        project.getTargetDurationSeconds(),
        properties.wordsPerMinute());
  }

  private void renumber(UUID projectId) {
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    for (int i = 0; i < list.size(); i++) {
      list.get(i).moveTo(i + 1);
    }
  }

  private static SavedPlan summary(List<Scene> list) {
    return new SavedPlan(
        list.size(),
        list.stream().mapToInt(Scene::getDurationSeconds).sum(),
        list.stream().mapToInt(Scene::wordCount).sum());
  }

  private Scene requireScene(UUID projectId, UUID sceneId) {
    requireProject(projectId);
    return scenes
        .findByIdAndProjectId(sceneId, projectId)
        .orElseThrow(() -> new ResourceNotFoundException("Scene", sceneId));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }
}
