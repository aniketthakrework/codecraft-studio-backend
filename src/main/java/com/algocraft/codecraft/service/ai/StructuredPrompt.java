package com.algocraft.codecraft.service.ai;

import java.util.Map;

/**
 * A request for JSON output that must conform to {@code jsonSchema}.
 *
 * @param operation stable name of the use case (e.g. {@code topic.generate}); used for usage
 *     tracking and by the fake provider to pick a canned response
 * @param systemPrompt instructions
 * @param userPrompt the rendered task
 * @param schemaName identifier for the schema (letters, digits, underscores)
 * @param jsonSchema JSON Schema for the response; for strict mode every object must list all its
 *     properties as required and set {@code additionalProperties: false}
 */
public record StructuredPrompt(
    String operation,
    String systemPrompt,
    String userPrompt,
    String schemaName,
    Map<String, Object> jsonSchema) {}
