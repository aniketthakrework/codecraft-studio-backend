package com.algocraft.codecraft.model.enums;

/** How a script version came to exist. */
public enum ScriptOrigin {
  /** Whole script written by the AI. */
  GENERATED,
  /** Copy of the previous version with one section rewritten by the AI. */
  SECTION_REGENERATED,
  /** Changed by hand in the script editor. */
  EDITED,
  /** Copy of an older version brought back as the newest one. */
  RESTORED
}
