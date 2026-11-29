package com.algocraft.codecraft.service.voice;

import com.algocraft.codecraft.model.VoiceSettings;

/**
 * One piece of narration to speak.
 *
 * @param previousText narration just before, so the voice continues naturally (may be null)
 * @param nextText narration just after (may be null)
 * @param voiceId provider voice id (may be null for providers that do not need one)
 * @param modelId provider model; null means the provider default
 */
public record SpeechRequest(
    String text,
    String previousText,
    String nextText,
    String voiceId,
    String modelId,
    VoiceSettings settings) {}
