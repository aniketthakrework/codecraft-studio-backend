package com.algocraft.codecraft.model.enums;

/** Every kind of background work. Each value needs exactly one {@code JobHandler}. */
public enum JobType {
  /** Round-trip to the configured text provider to verify key, model and structured output. */
  AI_HEALTH_CHECK,
  /** Generates topic ideas with AI and stores the new (non-duplicate) ones. */
  TOPIC_GENERATION
}
