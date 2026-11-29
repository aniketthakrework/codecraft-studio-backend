package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.dto.ai.ScriptDraft;
import com.algocraft.codecraft.dto.ai.ScriptSectionDraft;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.ScriptService;
import com.algocraft.codecraft.service.ScriptService.FactInput;
import com.algocraft.codecraft.service.ScriptService.RunInput;
import com.algocraft.codecraft.service.ScriptService.SavedScript;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Writes a script from the project's verified facts, or rewrites one section of the current
 * version. Facts are given to the AI as F1..Fn and the returned refs are mapped back to fact ids.
 */
@Component
public class ScriptJobHandler implements JobHandler {

  static final String GENERATE = "script.generate";
  static final String SECTION = "script.section";
  private static final String NONE = "(none)";

  private final ScriptService scripts;
  private final PromptTemplateService prompts;
  private final AiTextService ai;

  public ScriptJobHandler(ScriptService scripts, PromptTemplateService prompts, AiTextService ai) {
    this.scripts = scripts;
    this.prompts = prompts;
    this.ai = ai;
  }

  @Override
  public JobType type() {
    return JobType.SCRIPT_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    UUID projectId = context.projectId();
    if (projectId == null) {
      throw new NonRetryableException("Script job has no project");
    }
    Integer sectionIndex =
        context.payload().get("sectionIndex") instanceof Number n ? n.intValue() : null;
    Object rawInstructions = context.payload().get("instructions");
    String instructions = rawInstructions == null ? null : rawInstructions.toString();

    context.progress(5, "Gathering verified facts");
    RunInput input = scripts.beginRun(projectId);
    if (input.facts().isEmpty()) {
      throw new NonRetryableException("The project has no verified facts to write from");
    }
    Map<String, UUID> refs = ScriptService.factRefs(input.facts());
    String factsText = factsText(input.facts());

    return sectionIndex == null
        ? generateWhole(context, input, refs, factsText, instructions)
        : rewriteSection(context, input, refs, factsText, sectionIndex, instructions);
  }

  private Map<String, Object> generateWhole(
      JobContext context,
      RunInput input,
      Map<String, UUID> refs,
      String factsText,
      String instructions) {
    context.progress(15, "Writing the script");
    Map<String, Object> vars = new HashMap<>(common(input, factsText, instructions));
    vars.put("targetWords", input.targetWords());
    vars.put(
        "targetMinutes",
        String.format(Locale.ROOT, "%.1f", input.targetWords() / (double) input.wordsPerMinute()));
    vars.put("wordsPerMinute", input.wordsPerMinute());
    vars.put("summary", orNone(input.researchSummary()));
    vars.put(
        "outline",
        input.outline().isEmpty() ? NONE : "- " + String.join("\n- ", input.outline()));

    var result =
        ai.generate(
            new AiRequest<>(
                GENERATE,
                prompts.render(GENERATE, vars),
                "script_draft",
                ScriptDraft.SCHEMA,
                ScriptDraft.class,
                context.projectId(),
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(90, "Saving the new version");
    String note =
        instructions == null
            ? "Generated from %d verified facts".formatted(refs.size())
            : "Regenerated: " + truncate(instructions, 200);
    SavedScript saved =
        scripts.saveGenerated(
            context.projectId(),
            context.jobId(),
            result.value(),
            refs,
            note,
            new HashMap<>(result.metadata()));
    return output(saved, refs.size(), result.metadata());
  }

  private Map<String, Object> rewriteSection(
      JobContext context,
      RunInput input,
      Map<String, UUID> refs,
      String factsText,
      int index,
      String instructions) {
    if (input.current() == null) {
      throw new NonRetryableException("There is no script to rewrite a section of");
    }
    List<ScriptSection> sections = input.current().sections();
    if (index >= sections.size()) {
      throw new NonRetryableException("Section %d does not exist".formatted(index + 1));
    }
    ScriptSection target = sections.get(index);
    context.progress(15, "Rewriting section %d: %s".formatted(index + 1, target.heading()));

    Map<String, Object> vars = new HashMap<>(common(input, factsText, instructions));
    vars.put("script", scriptText(input.current().title(), sections, refs));
    vars.put("sectionNumber", index + 1);
    vars.put("heading", target.heading());
    vars.put("kind", target.kind().name());
    vars.put("sectionWords", target.wordCount());

    var result =
        ai.generate(
            new AiRequest<>(
                SECTION,
                prompts.render(SECTION, vars),
                "script_section",
                ScriptSectionDraft.SCHEMA,
                ScriptSectionDraft.class,
                context.projectId(),
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(90, "Saving the new version");
    String note =
        "Rewrote section %d (%s)".formatted(index + 1, target.heading())
            + (instructions == null ? "" : ": " + truncate(instructions, 160));
    SavedScript saved =
        scripts.saveSection(
            context.projectId(),
            context.jobId(),
            index,
            result.value(),
            refs,
            note,
            new HashMap<>(result.metadata()));
    Map<String, Object> out = output(saved, refs.size(), result.metadata());
    out.put("sectionIndex", index);
    return out;
  }

  private static Map<String, Object> common(RunInput input, String factsText, String instructions) {
    return Map.of(
        "channelName", input.channelName(),
        "title", input.title(),
        "audience", input.audience(),
        "language", input.language(),
        "facts", factsText,
        "instructions", instructions == null ? NONE : instructions);
  }

  private static Map<String, Object> output(
      SavedScript saved, int factsGiven, Map<String, Object> metadata) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("versionNumber", saved.versionNumber());
    out.put("wordCount", saved.wordCount());
    out.put("sections", saved.sections());
    out.put("factsGiven", factsGiven);
    out.put("droppedFactRefs", saved.droppedRefs());
    out.put("ai", new HashMap<>(metadata));
    return out;
  }

  static String factsText(List<FactInput> facts) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < facts.size(); i++) {
      FactInput f = facts.get(i);
      sb.append("[F").append(i + 1).append("] ").append(f.claim().strip());
      if (f.explanation() != null && !f.explanation().isBlank()) {
        sb.append("\n    In plain words: ").append(f.explanation().strip());
      }
      sb.append('\n');
    }
    return sb.toString().strip();
  }

  /** The current script as plain text, with fact ids, for section rewrites. */
  static String scriptText(String title, List<ScriptSection> sections, Map<String, UUID> refs) {
    Map<UUID, String> byId = new HashMap<>();
    refs.forEach((ref, id) -> byId.put(id, ref));
    StringBuilder sb = new StringBuilder("Title: ").append(title).append("\n\n");
    for (int i = 0; i < sections.size(); i++) {
      ScriptSection s = sections.get(i);
      sb.append("Section ")
          .append(i + 1)
          .append(" [")
          .append(s.kind())
          .append("] ")
          .append(s.heading());
      List<String> cited =
          s.factIds().stream().map(byId::get).filter(r -> r != null).toList();
      if (!cited.isEmpty()) {
        sb.append(" (facts: ").append(String.join(", ", cited)).append(')');
      }
      sb.append('\n').append(s.narration()).append("\n\n");
    }
    return sb.toString().strip();
  }

  private static String orNone(String s) {
    return s == null || s.isBlank() ? NONE : s;
  }

  private static String truncate(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max - 1) + "…";
  }
}
