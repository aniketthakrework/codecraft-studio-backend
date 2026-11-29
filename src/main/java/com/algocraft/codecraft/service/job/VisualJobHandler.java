package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.dto.ai.AnimationFrames;
import com.algocraft.codecraft.dto.ai.DiagramSvg;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.VisualService;
import com.algocraft.codecraft.service.VisualService.SceneInput;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.AiUsageService;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import com.algocraft.codecraft.service.visual.CardRenderer;
import com.algocraft.codecraft.service.visual.Frame;
import com.algocraft.codecraft.service.visual.ImageGenerationProvider;
import com.algocraft.codecraft.service.visual.SvgRasterizer;
import com.algocraft.codecraft.service.visual.VisualStyleGuide;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Draws each scene's visual according to its type, one scene at a time (finished scenes survive
 * retries): code demos as local code cards, diagrams and animations as AI-written SVG rendered to
 * PNG, illustrations with the image provider, and title cards where no media is generated.
 */
@Component
public class VisualJobHandler implements JobHandler {

  static final String DIAGRAM = "visual.diagram";
  static final String ANIMATION = "visual.animation";

  private final VisualService visuals;
  private final PromptTemplateService prompts;
  private final AiTextService ai;
  private final AiUsageService usage;
  private final ImageGenerationProvider images;
  private final SvgRasterizer rasterizer;
  private final CardRenderer cards;

  public VisualJobHandler(
      VisualService visuals,
      PromptTemplateService prompts,
      AiTextService ai,
      AiUsageService usage,
      ImageGenerationProvider images,
      SvgRasterizer rasterizer,
      CardRenderer cards) {
    this.visuals = visuals;
    this.prompts = prompts;
    this.ai = ai;
    this.usage = usage;
    this.images = images;
    this.rasterizer = rasterizer;
    this.cards = cards;
  }

  @Override
  public JobType type() {
    return JobType.VISUAL_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    UUID projectId = context.projectId();
    if (projectId == null) {
      throw new NonRetryableException("Visual job has no project");
    }
    if (!(context.payload().get("sceneIds") instanceof List<?> raw) || raw.isEmpty()) {
      throw new NonRetryableException("Visual job has no scenes");
    }
    List<UUID> sceneIds = raw.stream().map(o -> UUID.fromString(o.toString())).toList();

    Map<String, Integer> byKind = new LinkedHashMap<>();
    int skipped = 0;
    int frames = 0;
    for (int i = 0; i < sceneIds.size(); i++) {
      if (context.isCancelRequested()) {
        return result(byKind, skipped, frames, true);
      }
      Optional<SceneInput> next = visuals.beginScene(projectId, sceneIds.get(i), context.jobId());
      if (next.isEmpty()) {
        skipped++;
        continue;
      }
      SceneInput scene = next.get();
      context.progress(
          5 + 90 * i / sceneIds.size(),
          "Drawing scene %d (%d of %d)".formatted(scene.sequenceNumber(), i + 1, sceneIds.size()));
      Drawn drawn = draw(context, scene);
      visuals.saveFrames(
          projectId,
          context.jobId(),
          scene,
          drawn.kind(),
          drawn.placeholder(),
          drawn.provider(),
          drawn.frames(),
          drawn.metadata());
      byKind.merge(drawn.kind(), 1, Integer::sum);
      frames += drawn.frames().size();
    }
    return result(byKind, skipped, frames, false);
  }

  private Drawn draw(JobContext context, SceneInput s) {
    return switch (s.visualType()) {
      case CODE_DEMO ->
          s.codeSnippet() == null
              ? placeholder(s, "Code demo — no code yet", "Add a code snippet to this scene.")
              : new Drawn(
                  "CODE_CARD",
                  false,
                  "local",
                  List.of(cards.codeCard(s.title(), s.codeSnippet(), s.codeLanguage())),
                  Map.of());
      case DIAGRAM -> diagram(context, s);
      case ANIMATION -> animation(context, s);
      case IMAGE -> illustration(context, s);
      case PRESENTER ->
          placeholder(s, "Presenter — placeholder", "Record or generate a presenter clip for this scene.");
      case VIDEO_CLIP ->
          placeholder(s, "Video clip — placeholder", "Add stock footage or a screen recording for this scene.");
    };
  }

  private Drawn diagram(JobContext context, SceneInput s) {
    var result =
        ai.generate(
            new AiRequest<>(
                DIAGRAM,
                prompts.render(DIAGRAM, vars(s)),
                "diagram_svg",
                DiagramSvg.SCHEMA,
                DiagramSvg.class,
                context.projectId(),
                context.jobId()));
    Frame frame = render(result.value().svg(), 0, result.value().caption());
    return new Drawn("AI_DIAGRAM", false, result.provider(), List.of(frame), new HashMap<>(result.metadata()));
  }

  private Drawn animation(JobContext context, SceneInput s) {
    var result =
        ai.generate(
            new AiRequest<>(
                ANIMATION,
                prompts.render(ANIMATION, vars(s)),
                "animation_frames",
                AnimationFrames.SCHEMA,
                AnimationFrames.class,
                context.projectId(),
                context.jobId()));
    List<AnimationFrames.Keyframe> keyframes = new ArrayList<>(result.value().frames());
    keyframes.sort(Comparator.comparingDouble(AnimationFrames.Keyframe::atFraction));
    List<Frame> frames = new ArrayList<>();
    for (int i = 0; i < keyframes.size(); i++) {
      AnimationFrames.Keyframe k = keyframes.get(i);
      frames.add(render(k.svg(), i == 0 ? 0 : k.atFraction(), k.caption()));
    }
    return new Drawn("AI_ANIMATION", false, result.provider(), frames, new HashMap<>(result.metadata()));
  }

  private Drawn illustration(JobContext context, SceneInput s) {
    usage.assertWithinBudget(images.isFree());
    String prompt =
        "Illustration for a software engineering explainer video, dark background (#0f1117) with blue "
            + "and green accents, clean flat style, 16:9 composition. Do not include any text, letters, "
            + "numbers, code or logos. Scene: "
            + s.visualPrompt();
    var image = images.generate(prompt);
    usage.recordImage(
        context.projectId(), context.jobId(), images.name(), image.model(), prompt.length(), image.costUsd());
    byte[] png = cards.cover(image.image());
    Map<String, Object> meta = new HashMap<>();
    meta.put("model", image.model());
    meta.put("costUsd", image.costUsd());
    return new Drawn("AI_IMAGE", false, images.name(), List.of(new Frame(png, 0, s.title(), null)), meta);
  }

  private Drawn placeholder(SceneInput s, String eyebrow, String detail) {
    Frame card = cards.titleCard(eyebrow, s.title(), detail + " " + s.visualPrompt(), s.channelName());
    return new Drawn("PLACEHOLDER", true, "local", List.of(card), Map.of());
  }

  /** Unusable SVG is retried: the next attempt asks the AI again. */
  private Frame render(String svg, double atFraction, String caption) {
    try {
      return rasterizer.render(svg, atFraction, caption);
    } catch (IllegalArgumentException e) {
      throw new AiProviderException("The AI's SVG could not be used: " + e.getMessage(), e);
    }
  }

  private static Map<String, Object> vars(SceneInput s) {
    return Map.of(
        "channelName", s.channelName(),
        "title", s.projectTitle(),
        "audience", s.audience(),
        "sequenceNumber", s.sequenceNumber(),
        "sceneTitle", s.title(),
        "narration", s.narration(),
        "visualPrompt", s.visualPrompt(),
        "svgRules", VisualStyleGuide.SVG_RULES);
  }

  private static Map<String, Object> result(
      Map<String, Integer> byKind, int skipped, int frames, boolean cancelled) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("scenes", byKind.values().stream().mapToInt(Integer::intValue).sum());
    out.put("frames", frames);
    out.put("skipped", skipped);
    out.put("byKind", new LinkedHashMap<>(byKind));
    if (cancelled) {
      out.put("cancelled", true);
    }
    return out;
  }

  private record Drawn(
      String kind, boolean placeholder, String provider, List<Frame> frames, Map<String, Object> metadata) {}
}
