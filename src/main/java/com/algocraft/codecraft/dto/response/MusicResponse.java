package com.algocraft.codecraft.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * The project's background music.
 *
 * @param license where the track comes from and under which terms (shown in the export metadata)
 * @param volume level under the narration before automatic ducking, 0–1
 */
public record MusicResponse(
    UUID assetId,
    String url,
    String originalName,
    String license,
    double volume,
    long fileSize,
    Instant uploadedAt) {}
