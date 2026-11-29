package com.algocraft.codecraft.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.algocraft.codecraft.model.enums.VisualType;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SceneTest {

  private static final int WPM = 130;

  @Test
  void durationFollowsNarrationLength() {
    Scene s = scene(words(130), visual(VisualType.DIAGRAM, null));
    assertThat(s.getDurationSeconds()).isEqualTo(60);

    s.edit(words(65), visual(VisualType.DIAGRAM, null), WPM);
    assertThat(s.getDurationSeconds()).isEqualTo(30);
    assertThat(s.isEdited()).isTrue();
  }

  @Test
  void veryShortNarrationStillGetsAMinimumDuration() {
    assertThat(scene("Subscribe.", visual(VisualType.PRESENTER, null)).getDurationSeconds())
        .isEqualTo(2);
  }

  @Test
  void codeLanguageIsDroppedWithoutCode() {
    Scene s = scene(words(10), new Scene.Visual("T", VisualType.DIAGRAM, "p", "  ", "java", null));
    assertThat(s.getCodeSnippet()).isNull();
    assertThat(s.getCodeLanguage()).isNull();
    assertThat(s.getRequiredAssets()).isEmpty();
  }

  @Test
  void replanKeepsNarrationAndCleansAssets() {
    Scene s = scene(words(20), visual(VisualType.IMAGE, null));
    String narration = s.getNarration();
    s.replanVisual(
        new Scene.Visual(
            " New ", VisualType.CODE_DEMO, " show code ", "int x = 1;", "java", List.of(" a ", " ")),
        UUID.randomUUID());
    assertThat(s.getNarration()).isEqualTo(narration);
    assertThat(s.getTitle()).isEqualTo("New");
    assertThat(s.getCodeLanguage()).isEqualTo("java");
    assertThat(s.getRequiredAssets()).containsExactly("a");
    assertThat(s.isEdited()).isFalse();
  }

  private static Scene scene(String narration, Scene.Visual visual) {
    return new Scene(UUID.randomUUID(), UUID.randomUUID(), 1, 0, narration, visual, null, WPM);
  }

  private static Scene.Visual visual(VisualType type, String code) {
    return new Scene.Visual("Title", type, "prompt", code, code == null ? null : "java", List.of());
  }

  private static String words(int n) {
    return "word ".repeat(n).strip();
  }
}
