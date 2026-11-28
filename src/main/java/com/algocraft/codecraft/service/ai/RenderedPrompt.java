package com.algocraft.codecraft.service.ai;

/** A prompt template with its placeholders filled in, plus the revision it came from. */
public record RenderedPrompt(String name, int version, String systemPrompt, String userPrompt) {}
