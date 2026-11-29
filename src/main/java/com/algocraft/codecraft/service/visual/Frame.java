package com.algocraft.codecraft.service.visual;

/**
 * One rendered 1920×1080 PNG of a scene visual.
 *
 * @param atFraction when the frame appears, as a fraction (0–1) of the scene's duration
 * @param caption what the frame shows (alt text); may be null
 * @param svg the SVG it was rasterised from, when there is one (kept for re-rendering)
 */
public record Frame(byte[] png, double atFraction, String caption, String svg) {}
