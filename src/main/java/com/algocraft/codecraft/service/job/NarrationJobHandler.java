package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.NarrationService;
import com.algocraft.codecraft.service.NarrationService.SceneSpeech;
import com.algocraft.codecraft.service.ai.AiUsageService;
import com.algocraft.codecraft.service.voice.SpeechRequest;
import com.algocraft.codecraft.service.voice.SpeechResult;
import com.algocraft.codecraft.service.voice.VoiceGenerationProvider;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Generates narration scene by scene. Each scene's audio is saved as soon as it is ready, so a
 * retry or cancellation keeps finished scenes and a retried job skips them.
 */
@Component
public class NarrationJobHandler implements JobHandler {

  private final NarrationService narration;
  private final VoiceGenerationProvider provider;
  private final AiUsageService usage;

  public NarrationJobHandler(
      NarrationService narration, VoiceGenerationProvider provider, AiUsageService usage) {
    this.narration = narration;
    this.provider = provider;
    this.usage = usage;
  }

  @Override
  public JobType type() {
    return JobType.NARRATION_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    UUID projectId = context.projectId();
    if (projectId == null) {
      throw new NonRetryableException("Narration job has no project");
    }
    UUID profileId = UUID.fromString(context.requireString("voiceProfileId"));
    List<UUID> sceneIds = sceneIds(context.payload().get("sceneIds"));

    int generated = 0;
    int skipped = 0;
    long durationMs = 0;
    long characters = 0;
    BigDecimal cost = BigDecimal.ZERO;
    for (int i = 0; i < sceneIds.size(); i++) {
      if (context.isCancelRequested()) {
        return result(generated, skipped, durationMs, characters, cost, true);
      }
      Optional<SceneSpeech> next =
          narration.beginScene(projectId, sceneIds.get(i), profileId, context.jobId());
      if (next.isEmpty()) {
        skipped++;
        continue;
      }
      SceneSpeech speech = next.get();
      context.progress(
          5 + 90 * i / sceneIds.size(),
          "Narrating scene %d (%d of %d)".formatted(speech.sequenceNumber(), i + 1, sceneIds.size()));

      usage.assertWithinBudget(provider.isFree());
      SpeechResult audio =
          provider.synthesize(
              new SpeechRequest(
                  speech.text(),
                  speech.previousText(),
                  speech.nextText(),
                  speech.voiceId(),
                  speech.modelId(),
                  speech.settings()));
      usage.recordSpeech(
          projectId,
          context.jobId(),
          provider.name(),
          "voice.narration",
          audio.model(),
          audio.characters(),
          audio.durationMs(),
          audio.costUsd());
      narration.saveAudio(projectId, context.jobId(), speech, audio);

      generated++;
      durationMs += audio.durationMs();
      characters += audio.characters();
      cost = cost.add(audio.costUsd());
    }
    return result(generated, skipped, durationMs, characters, cost, false);
  }

  private static Map<String, Object> result(
      int generated, int skipped, long durationMs, long characters, BigDecimal cost, boolean cancelled) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("generated", generated);
    out.put("skipped", skipped);
    out.put("durationMs", durationMs);
    out.put("characters", characters);
    out.put("costUsd", cost);
    if (cancelled) {
      out.put("cancelled", true);
    }
    return out;
  }

  private static List<UUID> sceneIds(Object raw) {
    if (!(raw instanceof List<?> list) || list.isEmpty()) {
      throw new NonRetryableException("Narration job has no scenes");
    }
    return list.stream().map(o -> UUID.fromString(o.toString())).toList();
  }
}
