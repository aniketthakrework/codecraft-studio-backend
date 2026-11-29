package com.algocraft.codecraft.model.enums;

/** Kinds of generated media. */
public enum AssetType {
  /** Spoken narration for one scene. */
  NARRATION_AUDIO,
  /** A 1920×1080 PNG shown during a scene; animations have several, ordered by part index. */
  VISUAL_FRAME,
  /** The rendered MP4 of the whole project (one current render). */
  VIDEO_RENDER,
  /** SRT subtitles matching the current render. */
  SUBTITLES,
  /** Background music uploaded for the project (licensed or original). */
  MUSIC,
  /** 1280×720 YouTube thumbnail. */
  THUMBNAIL
}
