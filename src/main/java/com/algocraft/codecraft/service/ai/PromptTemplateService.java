package com.algocraft.codecraft.service.ai;

import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.PromptTemplate;
import com.algocraft.codecraft.repository.PromptTemplateRepository;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads the active revision of a prompt and fills {@code {{placeholder}}} variables. */
@Service
@Transactional(readOnly = true)
public class PromptTemplateService {

  private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_]+)\\s*}}");

  private final PromptTemplateRepository templates;

  public PromptTemplateService(PromptTemplateRepository templates) {
    this.templates = templates;
  }

  public RenderedPrompt render(String name, Map<String, ?> variables) {
    PromptTemplate template =
        templates
            .findByNameAndActiveTrue(name)
            .orElseThrow(() -> new NonRetryableException("No active prompt template '" + name + "'"));
    return new RenderedPrompt(
        template.getName(),
        template.getVersion(),
        fill(template.getSystemPrompt(), variables, name),
        fill(template.getUserTemplate(), variables, name));
  }

  static String fill(String text, Map<String, ?> variables, String templateName) {
    Matcher m = PLACEHOLDER.matcher(text);
    StringBuilder out = new StringBuilder();
    while (m.find()) {
      String key = m.group(1);
      Object value = variables.get(key);
      if (value == null) {
        throw new NonRetryableException(
            "Prompt '%s' needs variable '%s'".formatted(templateName, key));
      }
      m.appendReplacement(out, Matcher.quoteReplacement(value.toString()));
    }
    m.appendTail(out);
    return out.toString();
  }
}
