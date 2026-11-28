package com.algocraft.codecraft.service.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.algocraft.codecraft.exception.NonRetryableException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PromptTemplateServiceTest {

  @Test
  void fillsPlaceholdersAllowingWhitespace() {
    String out =
        PromptTemplateService.fill(
            "Explain {{topic}} for a {{ level }} audience.",
            Map.of("topic", "HashMap", "level", "junior"),
            "t");
    assertThat(out).isEqualTo("Explain HashMap for a junior audience.");
  }

  @Test
  void keepsSpecialCharactersInValuesLiteral() {
    String out = PromptTemplateService.fill("Code: {{code}}", Map.of("code", "map.put(\"$k\", v)"), "t");
    assertThat(out).isEqualTo("Code: map.put(\"$k\", v)");
  }

  @Test
  void missingVariableIsAPermanentError() {
    assertThatThrownBy(() -> PromptTemplateService.fill("{{topic}}", Map.of(), "topic.generate"))
        .isInstanceOf(NonRetryableException.class)
        .hasMessageContaining("topic.generate")
        .hasMessageContaining("topic");
  }
}
