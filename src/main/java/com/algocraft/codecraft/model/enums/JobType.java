package com.algocraft.codecraft.model.enums;

/** Every kind of background work. Each value needs exactly one {@code JobHandler}. */
public enum JobType {
  /** Round-trip to the configured text provider to verify key, model and structured output. */
  AI_HEALTH_CHECK,
  /** Generates topic ideas with AI and stores the new (non-duplicate) ones. */
  TOPIC_GENERATION,
  /** Chooses sources, downloads them, and writes a fact-checked research brief for a project. */
  RESEARCH_GENERATION,
  /** Writes a whole script, or rewrites one section, from the project's verified facts. */
  SCRIPT_GENERATION,
  /** Splits the approved script into scenes, or re-plans one scene's visuals. */
  SCENE_GENERATION,
  /** Speaks scene narration with the voice provider and stores the audio files. */
  NARRATION_GENERATION,
  /** Renders scene visuals: code cards, AI-drawn SVG diagrams/animations, illustrations, placeholders. */
  VISUAL_GENERATION,
  /** Assembles narration and frames into the final MP4 with FFmpeg, plus SRT subtitles. */
  VIDEO_RENDER,
  /** Writes YouTube titles, description, tags and hashtags with AI. */
  METADATA_GENERATION,
  /** Copies the video, thumbnail and subtitles and writes the metadata files into an export folder. */
  EXPORT_PACKAGE
}
