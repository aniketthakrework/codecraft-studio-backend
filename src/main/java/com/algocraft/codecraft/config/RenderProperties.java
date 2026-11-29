package com.algocraft.codecraft.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Video rendering with FFmpeg ({@code codecraft.render.*}).
 *
 * @param ffmpegPath ffmpeg executable; blank = find it on PATH or in {@code
 *     %LOCALAPPDATA%\Programs\ffmpeg\bin}
 * @param preset x264 preset; faster presets use less CPU time but give larger files
 * @param crf x264 quality (lower is better; 18–23 is typical)
 * @param threads FFmpeg threads per process, to keep the laptop responsive
 * @param sceneGapMs silence after each scene's narration
 * @param crossfadeSeconds fade between animation frames
 * @param sceneFadeSeconds fade from/to black at the start and end of each scene (0 = hard cuts)
 * @param processTimeout upper bound for one FFmpeg run
 */
@Validated
@ConfigurationProperties(prefix = "codecraft.render")
public record RenderProperties(
    String ffmpegPath,
    @Min(160) @Max(3840) int width,
    @Min(90) @Max(2160) int height,
    @Min(1) @Max(60) int fps,
    @NotBlank String preset,
    @Min(0) @Max(51) int crf,
    @NotBlank String audioBitrate,
    @Min(1) @Max(16) int threads,
    @Min(0) @Max(5000) int sceneGapMs,
    @DecimalMin("0") @DecimalMax("2") double crossfadeSeconds,
    @DecimalMin("0") @DecimalMax("1") double sceneFadeSeconds,
    boolean subtitleTrack,
    @NotNull Duration processTimeout) {}
