package com.algocraft.codecraft.service.visual;

import java.awt.Color;

/** One look for every generated visual: canvas size and channel palette (dark theme). */
public final class VisualStyleGuide {

  public static final int WIDTH = 1920;
  public static final int HEIGHT = 1080;

  public static final Color BACKGROUND = new Color(0x0f1117);
  public static final Color SURFACE = new Color(0x171b25);
  public static final Color BORDER = new Color(0x2a3040);
  public static final Color TEXT = new Color(0xe6e8ee);
  public static final Color MUTED = new Color(0x9aa3b5);
  public static final Color PRIMARY = new Color(0x7c9cff);
  public static final Color SUCCESS = new Color(0x3fb97a);
  public static final Color WARN = new Color(0xe5a13a);
  public static final Color DANGER = new Color(0xef5f6b);

  /** Palette and rules handed to the AI when it draws SVG. */
  public static final String SVG_RULES =
      """
      Canvas: <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1920 1080">, landscape 16:9.
      Palette: background #0f1117, panels #171b25, borders #2a3040, text #e6e8ee, secondary text #9aa3b5,
      primary #7c9cff, success #3fb97a, warning #e5a13a, error #ef5f6b.
      Start with a full-size background rect. Use font-family="Segoe UI, Arial, sans-serif" (monospace:
      "Consolas, monospace") with text at least 28px so it reads on a phone. Leave 80px margins.
      Use only basic shapes, paths, text, groups, markers and gradients. No scripts, no images, no external
      links or fonts, no CSS @import.""";

  private VisualStyleGuide() {}

  public static String hex(Color c) {
    return String.format("#%06x", c.getRGB() & 0xffffff);
  }
}
