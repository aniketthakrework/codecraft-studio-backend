package com.algocraft.codecraft.model.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Video project lifecycle (PLAN.md §6). Transitions are driven by the workflow module in later
 * milestones.
 */
public enum ProjectStatus {
  DRAFT,
  RESEARCHING,
  RESEARCH_READY,
  SCRIPT_GENERATING,
  SCRIPT_REVIEW,
  SCRIPT_APPROVED,
  ASSET_GENERATING,
  VOICE_GENERATING,
  READY_TO_RENDER,
  RENDERING,
  VIDEO_REVIEW,
  APPROVED,
  EXPORTED,
  FAILED,
  CANCELLED,
  REQUIRES_REVISION;

  private static final Set<ProjectStatus> IN_PRODUCTION =
      EnumSet.of(
          RESEARCHING,
          RESEARCH_READY,
          SCRIPT_GENERATING,
          SCRIPT_APPROVED,
          ASSET_GENERATING,
          VOICE_GENERATING,
          READY_TO_RENDER,
          RENDERING,
          REQUIRES_REVISION);

  private static final Set<ProjectStatus> AWAITING_APPROVAL =
      EnumSet.of(SCRIPT_REVIEW, VIDEO_REVIEW);

  private static final Set<ProjectStatus> COMPLETED = EnumSet.of(APPROVED, EXPORTED);

  /** Projects in these states can no longer be edited. */
  private static final Set<ProjectStatus> LOCKED = EnumSet.of(EXPORTED, CANCELLED);

  public boolean isInProduction() {
    return IN_PRODUCTION.contains(this);
  }

  public boolean isAwaitingApproval() {
    return AWAITING_APPROVAL.contains(this);
  }

  public boolean isCompleted() {
    return COMPLETED.contains(this);
  }

  public boolean isLocked() {
    return LOCKED.contains(this);
  }
}
