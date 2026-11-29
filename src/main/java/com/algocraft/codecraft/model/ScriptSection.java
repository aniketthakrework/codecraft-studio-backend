package com.algocraft.codecraft.model;

import com.algocraft.codecraft.model.enums.ScriptSectionKind;
import java.util.List;
import java.util.UUID;

/**
 * One part of a script, stored inside {@link Script#getSections()} as JSON.
 *
 * @param narration the exact words to be spoken
 * @param factIds verified research facts the narration relies on
 */
public record ScriptSection(
    ScriptSectionKind kind, String heading, String narration, List<UUID> factIds) {

  public ScriptSection {
    factIds = factIds == null ? List.of() : List.copyOf(factIds);
  }

  public int wordCount() {
    return Script.countWords(narration);
  }
}
