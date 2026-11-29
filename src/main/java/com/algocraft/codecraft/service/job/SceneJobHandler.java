package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.dto.ai.ScenePlan;
import com.algocraft.codecraft.dto.ai.SceneVisualDraft;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.SceneService;
import com.algocraft.codecraft.service.SceneService.Common;
import com.algocraft.codecraft.service.SceneService.PlanInput;
import com.algocraft.codecraft.service.SceneService.SavedPlan;
import com.algocraft.codecraft.service.SceneService.SceneInput;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Splits the approved script into scenes ({@code scene.plan}), or re-plans the visuals of one scene
 * ({@code scene.visual}) when the payload names a {@code sceneId}.
 */
@Component
public class SceneJobHandler implements JobHandler {

  static final String PLAN = "scene.plan";
  static final String VISUAL = "scene.visual";
  private static final String NONE = "(none)";

  private final SceneService scenes;
  private final PromptTemplateService prompts;
  private final AiTextService ai;

  public SceneJobHandler(SceneService scenes, PromptTemplateService prompts, AiTextService ai) {
    this.scenes = scenes;
    this.prompts = prompts;
    this.ai = ai;
  }

  @Override
  public JobType type() {
    return JobType.SCENE_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    if (context.projectId() == null) {
      throw new NonRetryableException("Scene job has no project");
    }
    Object rawInstructions = context.payload().get("instructions");
    String instructions = rawInstructions == null ? NONE : rawInstructions.toString();
    Object sceneId = context.payload().get("sceneId");
    return sceneId == null
        ? plan(context, instructions)
        : replan(context, UUID.fromString(sceneId.toString()), instructions);
  }

  private Map<String, Object> plan(JobContext context, String instructions) {
    context.progress(5, "Reading the approved script");
    PlanInput input = scenes.beginPlan(context.projectId());

    context.progress(15, "Planning scenes");
    Map<String, Object> vars = new HashMap<>(common(input.project(), instructions));
    vars.put("script", scriptText(input.scriptTitle(), input.sections()));
    vars.put("scriptWords", input.scriptWordCount());
    var result =
        ai.generate(
            new AiRequest<>(
                PLAN,
                prompts.render(PLAN, vars),
                "scene_plan",
                ScenePlan.SCHEMA,
                ScenePlan.class,
                context.projectId(),
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(90, "Saving scenes");
    SavedPlan saved =
        scenes.savePlan(
            context.projectId(),
            context.jobId(),
            input.scriptId(),
            result.value(),
            input.sections().size());
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("scenes", saved.scenes());
    out.put("totalSeconds", saved.totalSeconds());
    out.put("sceneWords", saved.sceneWords());
    out.put("scriptWords", input.scriptWordCount());
    out.put("ai", new HashMap<>(result.metadata()));
    return out;
  }

  private Map<String, Object> replan(JobContext context, UUID sceneId, String instructions) {
    context.progress(10, "Reading the scene");
    SceneInput input = scenes.beginReplan(context.projectId(), sceneId);

    context.progress(20, "Re-planning scene %d visuals".formatted(input.sequenceNumber()));
    Map<String, Object> vars = new HashMap<>(common(input.project(), instructions));
    vars.put("sequenceNumber", input.sequenceNumber());
    vars.put("sceneCount", input.sceneCount());
    vars.put("sceneTitle", input.title());
    vars.put("narration", input.narration());
    vars.put("currentVisualType", input.visualType());
    vars.put("currentVisualPrompt", input.visualPrompt());
    vars.put("previousNarration", orNone(input.previousNarration()));
    vars.put("nextNarration", orNone(input.nextNarration()));
    var result =
        ai.generate(
            new AiRequest<>(
                VISUAL,
                prompts.render(VISUAL, vars),
                "scene_visual",
                SceneVisualDraft.SCHEMA,
                SceneVisualDraft.class,
                context.projectId(),
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(90, "Saving the scene");
    scenes.saveVisual(context.projectId(), sceneId, context.jobId(), result.value());
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("sceneId", sceneId.toString());
    out.put("sequenceNumber", input.sequenceNumber());
    out.put("visualType", result.value().visualType().name());
    out.put("ai", new HashMap<>(result.metadata()));
    return out;
  }

  private static Map<String, Object> common(Common p, String instructions) {
    return Map.of(
        "channelName", p.channelName(),
        "title", p.title(),
        "audience", p.audience(),
        "videoFormat", p.videoFormat(),
        "visualStyle", p.visualStyle(),
        "targetSeconds", p.targetSeconds(),
        "wordsPerMinute", p.wordsPerMinute(),
        "instructions", instructions);
  }

  /** The script with 1-based section numbers, as the plan prompt refers to them. */
  static String scriptText(String title, List<ScriptSection> sections) {
    StringBuilder sb = new StringBuilder("Title: ").append(title).append("\n\n");
    for (int i = 0; i < sections.size(); i++) {
      ScriptSection s = sections.get(i);
      sb.append("Section ")
          .append(i + 1)
          .append(" [")
          .append(s.kind())
          .append("] ")
          .append(s.heading())
          .append(" (")
          .append(Script.countWords(s.narration()))
          .append(" words)\n")
          .append(s.narration())
          .append("\n\n");
    }
    return sb.toString().strip();
  }

  private static String orNone(String s) {
    return s == null || s.isBlank() ? NONE : s;
  }
}
