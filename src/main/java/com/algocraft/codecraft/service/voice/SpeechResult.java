package com.algocraft.codecraft.service.voice;

import com.algocraft.codecraft.model.WordTiming;
import java.math.BigDecimal;
import java.util.List;

/**
 * Generated audio plus what is worth storing with it.
 *
 * @param extension file extension without the dot, e.g. {@code mp3}
 * @param words when each word is spoken (used for subtitles); may be empty
 * @param characters billed characters
 */
public record SpeechResult(
    byte[] audio,
    String mimeType,
    String extension,
    long durationMs,
    List<WordTiming> words,
    String model,
    long characters,
    BigDecimal costUsd) {}
