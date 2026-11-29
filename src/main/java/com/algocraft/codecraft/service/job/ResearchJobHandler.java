package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.config.ResearchProperties;
import com.algocraft.codecraft.dto.ai.ResearchBrief;
import com.algocraft.codecraft.dto.ai.ResearchPlan;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.ResearchSource;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.ResearchService;
import com.algocraft.codecraft.service.ResearchService.RunInput;
import com.algocraft.codecraft.service.ResearchService.SavedBrief;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import com.algocraft.codecraft.service.research.SourcePolicy;
import com.algocraft.codecraft.service.research.WebPageFetcher;
import java.net.URI;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Grounded research in three steps: the AI proposes authoritative pages, the app downloads them,
 * then the AI writes a brief using only the downloaded text and citing it by id.
 */
@Component
public class ResearchJobHandler implements JobHandler {

  static final String PLAN = "research.plan";
  static final String BRIEF = "research.brief";

  private final ResearchService research;
  private final PromptTemplateService prompts;
  private final AiTextService ai;
  private final WebPageFetcher fetcher;
  private final ResearchProperties properties;

  public ResearchJobHandler(
      ResearchService research,
      PromptTemplateService prompts,
      AiTextService ai,
      WebPageFetcher fetcher,
      ResearchProperties properties) {
    this.research = research;
    this.prompts = prompts;
    this.ai = ai;
    this.fetcher = fetcher;
    this.properties = properties;
  }

  @Override
  public JobType type() {
    return JobType.RESEARCH_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    UUID projectId = context.projectId();
    if (projectId == null) {
      throw new NonRetryableException("Research job has no project");
    }

    context.progress(5, "Choosing sources");
    RunInput input = research.beginRun(projectId);
    String keyPoints =
        input.keyPoints().isEmpty()
            ? "(not specified — cover what the title implies)"
            : "- " + String.join("\n- ", input.keyPoints());

    var plan =
        ai.generate(
            new AiRequest<>(
                PLAN,
                prompts.render(
                    PLAN,
                    Map.of(
                        "channelName", input.channelName(),
                        "title", input.title(),
                        "audience", input.audience(),
                        "keyPoints", keyPoints,
                        "maxSources", properties.maxSources(),
                        "allowedDomains", String.join(", ", properties.allowedDomains()),
                        "existingUrls",
                            input.existingUrls().isEmpty()
                                ? "(none)"
                                : String.join(", ", input.existingUrls()))),
                "research_plan",
                ResearchPlan.SCHEMA,
                ResearchPlan.class,
                projectId,
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    List<ResearchSource> toRead =
        research.addProposedSources(projectId, plan.value().sources(), properties.maxSources());

    // Download every source; S1..Sn are assigned to the readable ones in order.
    Map<String, UUID> refs = new LinkedHashMap<>();
    StringBuilder excerpts = new StringBuilder();
    int broken = 0;
    for (int i = 0; i < toRead.size(); i++) {
      ResearchSource source = toRead.get(i);
      context.progress(15 + 45 * i / Math.max(1, toRead.size()), "Reading " + host(source.getUrl()));
      URI uri = SourcePolicy.parse(source.getUrl());
      var page =
          uri == null
              ? WebPageFetcher.FetchedPage.failed(null, "Invalid URL")
              : fetcher.fetch(uri);
      ResearchSource saved = research.recordFetch(source.getId(), page, properties.storedCharsPerSource());
      if (!saved.isUsable()) {
        broken++;
        continue;
      }
      String ref = "S" + (refs.size() + 1);
      refs.put(ref, saved.getId());
      String text = saved.getContentExcerpt();
      excerpts
          .append('[')
          .append(ref)
          .append("] ")
          .append(saved.getTitle() == null ? saved.getUrl() : saved.getTitle())
          .append("\nURL: ")
          .append(saved.getUrl())
          .append("\nExcerpt:\n")
          .append(text, 0, Math.min(text.length(), properties.promptCharsPerSource()))
          .append("\n\n");
    }
    if (refs.isEmpty()) {
      // Usually a network problem: retrying later is worthwhile.
      throw new AiProviderException("None of the %d sources could be read".formatted(toRead.size()));
    }
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(65, "Writing the research brief");
    var brief =
        ai.generate(
            new AiRequest<>(
                BRIEF,
                prompts.render(
                    BRIEF,
                    Map.of(
                        "channelName", input.channelName(),
                        "title", input.title(),
                        "audience", input.audience(),
                        "keyPoints", keyPoints,
                        "sources", excerpts.toString().strip())),
                "research_brief",
                ResearchBrief.SCHEMA,
                ResearchBrief.class,
                projectId,
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(92, "Saving facts");
    SavedBrief saved = research.saveBrief(projectId, context.jobId(), brief.value(), refs);

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("sourcesRead", refs.size());
    out.put("sourcesBroken", broken);
    out.put("facts", saved.created());
    out.put("sourcedFacts", saved.sourced());
    out.put("aiExplanations", saved.created() - saved.sourced());
    out.put("keptReviewedFacts", saved.kept());
    out.put("plan", new HashMap<>(plan.metadata()));
    out.put("brief", new HashMap<>(brief.metadata()));
    return out;
  }

  private static String host(String url) {
    URI uri = SourcePolicy.parse(url);
    return uri == null ? url : uri.getHost();
  }
}
