package com.algocraft.codecraft.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.ScriptOrigin;
import com.algocraft.codecraft.model.enums.ScriptSectionKind;
import com.algocraft.codecraft.model.enums.ScriptStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScriptTest {

  private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");

  @Test
  void countsSpokenWordsAcrossSections() {
    Script s =
        script(
            ScriptOrigin.GENERATED,
            section("You call map dot put."),
            section("  Then   get,\nand out comes your value. "));
    assertThat(s.getWordCount()).isEqualTo(5 + 7);
    assertThat(Script.countWords(null)).isZero();
    assertThat(Script.countWords("   ")).isZero();
  }

  @Test
  void onlyHandEditedDraftsChangeInPlace() {
    assertThat(script(ScriptOrigin.EDITED, section("a")).isEditableInPlace()).isTrue();
    assertThat(script(ScriptOrigin.GENERATED, section("a")).isEditableInPlace()).isFalse();
    assertThat(script(ScriptOrigin.RESTORED, section("a")).isEditableInPlace()).isFalse();

    Script approved = script(ScriptOrigin.EDITED, section("a"));
    approved.approve(NOW);
    assertThat(approved.isEditableInPlace()).isFalse();
    assertThatThrownBy(() -> approved.revise("T", List.of(section("b")), null))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void reviseReplacesContentAndRecountsWords() {
    Script s = script(ScriptOrigin.EDITED, section("one two"));
    s.revise(" New title ", List.of(section("one two three")), "  tightened intro ");
    assertThat(s.getTitle()).isEqualTo("New title");
    assertThat(s.getWordCount()).isEqualTo(3);
    assertThat(s.getChangeNote()).isEqualTo("tightened intro");
  }

  @Test
  void approvesOnce() {
    Script s = script(ScriptOrigin.GENERATED, section("a"));
    s.approve(NOW);
    assertThat(s.getStatus()).isEqualTo(ScriptStatus.APPROVED);
    assertThat(s.getApprovedAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> s.approve(NOW)).isInstanceOf(ConflictException.class);
  }

  @Test
  void needsAtLeastOneSection() {
    assertThatThrownBy(() -> script(ScriptOrigin.GENERATED))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static ScriptSection section(String narration) {
    return new ScriptSection(ScriptSectionKind.EXPLANATION, "H", narration, null);
  }

  private static Script script(ScriptOrigin origin, ScriptSection... sections) {
    return new Script(
        UUID.randomUUID(), 1, origin, "Title", List.of(sections), null, null, null, Map.of());
  }
}
