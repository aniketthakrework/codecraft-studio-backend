package com.algocraft.codecraft.model.enums;

/** How a scene is shown on screen (PLAN.md, step 4). */
public enum VisualType {
  /** On-camera host, typically for the intro and outro. */
  PRESENTER,
  /** Programmatic animation of a process (SVG/HTML/CSS). */
  ANIMATION,
  /** Static technical diagram (Mermaid/SVG). */
  DIAGRAM,
  /** Syntax-highlighted code; the scene carries the code snippet. */
  CODE_DEMO,
  /** Supporting illustration; never used for code or precise text. */
  IMAGE,
  /** Stock footage or screen recording. */
  VIDEO_CLIP
}
