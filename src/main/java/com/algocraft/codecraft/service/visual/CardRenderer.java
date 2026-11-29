package com.algocraft.codecraft.service.visual;

import static com.algocraft.codecraft.service.visual.VisualStyleGuide.BACKGROUND;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.BORDER;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.HEIGHT;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.MUTED;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.PRIMARY;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.SUCCESS;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.SURFACE;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.TEXT;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.WARN;
import static com.algocraft.codecraft.service.visual.VisualStyleGuide.WIDTH;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;

/**
 * Visuals drawn locally with Java2D (free, deterministic): syntax-highlighted code cards, title
 * cards for placeholder scenes, and fitting any image onto the 1920×1080 canvas. Code is never
 * left to an image model (PLAN.md).
 */
@Component
public class CardRenderer {

  private static final Set<String> KEYWORDS =
      Set.of(
          "abstract", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
          "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally",
          "float", "for", "if", "implements", "import", "instanceof", "int", "interface", "long",
          "new", "package", "private", "protected", "public", "record", "return", "short",
          "static", "super", "switch", "this", "throw", "throws", "try", "var", "void",
          "volatile", "while", "yield", "null", "true", "false", "sealed", "permits", "let",
          "function", "def", "fn", "async", "await", "from", "as", "in", "of");
  private static final Pattern TOKEN =
      Pattern.compile(
          "(?<comment>//.*|#.*$)|(?<string>\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')"
              + "|(?<annotation>@\\w+)|(?<number>\\b\\d[\\d_]*(?:\\.\\d+)?[lLfFdD]?\\b)"
              + "|(?<word>\\b[A-Za-z_]\\w*\\b)");
  private static final Color COMMENT = new Color(0x6b7385);
  private static final Color STRING = new Color(0xa5d6a7);
  private static final Color NUMBER = new Color(0xf2b880);
  private static final Color TYPE = new Color(0x8bd5ff);

  private final String sansFamily;
  private final String monoFamily;

  public CardRenderer() {
    Set<String> available =
        Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
    this.sansFamily = first(available, Font.SANS_SERIF, "Segoe UI", "Inter", "Arial", "DejaVu Sans");
    this.monoFamily =
        first(available, Font.MONOSPACED, "JetBrains Mono", "Cascadia Code", "Consolas", "DejaVu Sans Mono");
  }

  /** A code demo: title bar, language chip, line numbers and highlighting. */
  public Frame codeCard(String title, String code, String language) {
    BufferedImage img = canvas();
    Graphics2D g = graphics(img);
    background(g);

    g.setFont(new Font(sansFamily, Font.BOLD, 52));
    g.setColor(TEXT);
    g.drawString(ellipsize(g.getFontMetrics(), title, WIDTH - 420), 100, 140);
    if (language != null && !language.isBlank()) {
      chip(g, language.toUpperCase(), WIDTH - 100, 102, SUCCESS);
    }

    List<String> lines = Arrays.asList(code.replace("\t", "    ").stripTrailing().split("\\R", -1));
    int longest = lines.stream().mapToInt(String::length).max().orElse(1);
    int px = 100;
    int pw = WIDTH - 200;
    int maxPh = HEIGHT - 300;
    int gutter = 90;
    float size =
        Math.min(
            44f,
            Math.min(
                (maxPh - 130) / (lines.size() * 1.45f),
                (pw - gutter - 80) / (Math.max(longest, 20) * 0.62f)));
    size = Math.max(size, 14f);
    int lineH = Math.round(size * 1.45f);
    // The panel fits the code and sits centred below the title.
    int ph = Math.min(maxPh, Math.max(380, lines.size() * lineH + 150));
    int py = 200 + (maxPh - ph) / 2;

    g.setColor(SURFACE);
    g.fill(new RoundRectangle2D.Double(px, py, pw, ph, 28, 28));
    g.setColor(BORDER);
    g.draw(new RoundRectangle2D.Double(px, py, pw, ph, 28, 28));
    for (int i = 0; i < 3; i++) {
      g.setColor(new Color[] {new Color(0xef5f6b), WARN, SUCCESS}[i]);
      g.fillOval(px + 30 + i * 30, py + 26, 16, 16);
    }

    Font mono = new Font(monoFamily, Font.PLAIN, Math.round(size));
    g.setFont(mono);
    FontMetrics fm = g.getFontMetrics();
    int y = py + 90 + fm.getAscent();
    for (int i = 0; i < lines.size() && y < py + ph - 20; i++) {
      g.setColor(COMMENT);
      String n = String.valueOf(i + 1);
      g.drawString(n, px + gutter - fm.stringWidth(n), y);
      drawHighlighted(g, lines.get(i), px + gutter + 40, y);
      y += lineH;
    }
    g.dispose();
    return new Frame(png(img), 0, "Code: " + title, null);
  }

  /** A labelled card for scenes without generated media (presenter, stock clip, missing code). */
  public Frame titleCard(String eyebrow, String title, String detail, String footer) {
    BufferedImage img = canvas();
    Graphics2D g = graphics(img);
    g.setPaint(new GradientPaint(0, 0, new Color(0x161b2e), WIDTH, HEIGHT, BACKGROUND));
    g.fillRect(0, 0, WIDTH, HEIGHT);
    g.setColor(new Color(124, 156, 255, 40));
    g.fillOval(WIDTH - 700, -300, 1000, 1000);

    g.setFont(new Font(sansFamily, Font.BOLD, 30));
    g.setColor(PRIMARY);
    g.drawString(eyebrow.toUpperCase(), 140, 380);

    g.setFont(new Font(sansFamily, Font.BOLD, 84));
    g.setColor(TEXT);
    int y = 480;
    for (String line : wrap(g.getFontMetrics(), title, WIDTH - 280, 2)) {
      g.drawString(line, 140, y);
      y += 100;
    }
    if (detail != null && !detail.isBlank()) {
      g.setFont(new Font(sansFamily, Font.PLAIN, 34));
      g.setColor(MUTED);
      y += 20;
      for (String line : wrap(g.getFontMetrics(), detail, WIDTH - 280, 4)) {
        g.drawString(line, 140, y);
        y += 48;
      }
    }
    if (footer != null) {
      g.setFont(new Font(sansFamily, Font.PLAIN, 28));
      g.setColor(MUTED);
      g.drawString(footer, 140, HEIGHT - 90);
    }
    g.dispose();
    return new Frame(png(img), 0, title, null);
  }

  /**
   * A 1280×720 YouTube thumbnail: big headline on the left, a scene frame fading in on the right,
   * channel name at the bottom. Text is sized to fill at most three lines.
   *
   * @param background a frame PNG to feature, or null for a plain gradient
   */
  public byte[] thumbnail(String headline, String channelName, byte[] background) {
    int w = 1280;
    int h = 720;
    BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = graphics(img);
    g.setPaint(new GradientPaint(0, 0, new Color(0x161b2e), w, h, BACKGROUND));
    g.fillRect(0, 0, w, h);

    if (background != null) {
      try {
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(background));
        if (src != null) {
          // The whole frame, shown like a screenshot card on the right.
          int bw = (int) (w * 0.58);
          int bh = bw * src.getHeight() / src.getWidth();
          int bx = w - bw - 36;
          int by = (h - bh) / 2;
          g.setColor(new Color(0, 0, 0, 120));
          g.fill(new RoundRectangle2D.Double(bx + 10, by + 14, bw, bh, 24, 24));
          g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
          g.setClip(new RoundRectangle2D.Double(bx, by, bw, bh, 24, 24));
          g.drawImage(src, bx, by, bw, bh, null);
          g.setClip(null);
          g.setColor(PRIMARY);
          g.setStroke(new java.awt.BasicStroke(4f));
          g.draw(new RoundRectangle2D.Double(bx, by, bw, bh, 24, 24));
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }

    int textWidth = (int) (w * 0.5);
    List<String> lines = List.of();
    int size = 120;
    for (; size >= 56; size -= 4) {
      g.setFont(new Font(sansFamily, Font.BOLD, size));
      lines = wrap(g.getFontMetrics(), headline, textWidth, 3);
      boolean fits =
          lines.stream().allMatch(l -> g.getFontMetrics().stringWidth(l) <= textWidth)
              && !lines.getLast().endsWith("…");
      if (fits) {
        break;
      }
    }
    g.setFont(new Font(sansFamily, Font.BOLD, Math.max(size, 56)));
    FontMetrics fm = g.getFontMetrics();
    int lineH = (int) (fm.getHeight() * 0.95);
    int y = (h - lineH * lines.size()) / 2 + fm.getAscent();
    for (String line : lines) {
      g.setColor(new Color(0, 0, 0, 140));
      g.drawString(line, 64 + 4, y + 4);
      g.setColor(TEXT);
      g.drawString(line, 64, y);
      y += lineH;
    }
    g.setColor(PRIMARY);
    g.fillRoundRect(64, y - fm.getAscent() + 24, 160, 12, 12, 12);

    if (channelName != null && !channelName.isBlank()) {
      g.setFont(new Font(sansFamily, Font.BOLD, 30));
      g.setColor(MUTED);
      g.drawString(channelName, 64, h - 48);
    }
    g.dispose();
    return png(img);
  }

  /** Scales an image to cover 1920×1080 (centre crop) and re-encodes it as PNG. */
  public byte[] cover(byte[] image) {
    BufferedImage src;
    try {
      src = ImageIO.read(new ByteArrayInputStream(image));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    if (src == null) {
      throw new IllegalArgumentException("Not a readable image");
    }
    double scale = Math.max((double) WIDTH / src.getWidth(), (double) HEIGHT / src.getHeight());
    int w = (int) Math.ceil(src.getWidth() * scale);
    int h = (int) Math.ceil(src.getHeight() * scale);
    BufferedImage img = canvas();
    Graphics2D g = graphics(img);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(src, (WIDTH - w) / 2, (HEIGHT - h) / 2, w, h, null);
    g.dispose();
    return png(img);
  }

  private void drawHighlighted(Graphics2D g, String line, int x, int y) {
    FontMetrics fm = g.getFontMetrics();
    Matcher m = TOKEN.matcher(line);
    int pos = 0;
    while (m.find()) {
      x = draw(g, fm, line.substring(pos, m.start()), TEXT, x, y);
      Color color;
      if (m.group("comment") != null) {
        color = COMMENT;
      } else if (m.group("string") != null) {
        color = STRING;
      } else if (m.group("annotation") != null) {
        color = WARN;
      } else if (m.group("number") != null) {
        color = NUMBER;
      } else {
        String word = m.group("word");
        color =
            KEYWORDS.contains(word) ? PRIMARY : Character.isUpperCase(word.charAt(0)) ? TYPE : TEXT;
      }
      x = draw(g, fm, m.group(), color, x, y);
      pos = m.end();
    }
    draw(g, fm, line.substring(pos), TEXT, x, y);
  }

  private static int draw(Graphics2D g, FontMetrics fm, String s, Color c, int x, int y) {
    if (s.isEmpty()) {
      return x;
    }
    g.setColor(c);
    g.drawString(s, x, y);
    return x + fm.stringWidth(s);
  }

  private void chip(Graphics2D g, String text, int right, int baseline, Color color) {
    g.setFont(new Font(sansFamily, Font.BOLD, 26));
    FontMetrics fm = g.getFontMetrics();
    int w = fm.stringWidth(text) + 36;
    int x = right - w;
    g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 40));
    g.fill(new RoundRectangle2D.Double(x, baseline - 34, w, 48, 24, 24));
    g.setColor(color);
    g.drawString(text, x + 18, baseline);
  }

  private static void background(Graphics2D g) {
    g.setColor(BACKGROUND);
    g.fillRect(0, 0, WIDTH, HEIGHT);
  }

  private static BufferedImage canvas() {
    return new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
  }

  private static Graphics2D graphics(BufferedImage img) {
    Graphics2D g = img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    return g;
  }

  static byte[] png(BufferedImage img) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(img, "png", out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<String> wrap(FontMetrics fm, String text, int maxWidth, int maxLines) {
    List<String> lines = new ArrayList<>();
    StringBuilder line = new StringBuilder();
    for (String word : text.strip().split("\\s+")) {
      String candidate = line.isEmpty() ? word : line + " " + word;
      if (fm.stringWidth(candidate) <= maxWidth || line.isEmpty()) {
        line.setLength(0);
        line.append(candidate);
      } else {
        lines.add(line.toString());
        line.setLength(0);
        line.append(word);
      }
    }
    if (!line.isEmpty()) {
      lines.add(line.toString());
    }
    if (lines.size() > maxLines) {
      List<String> cut = new ArrayList<>(lines.subList(0, maxLines));
      cut.set(maxLines - 1, ellipsize(fm, cut.get(maxLines - 1) + " …", maxWidth));
      return cut;
    }
    return lines;
  }

  private static String ellipsize(FontMetrics fm, String s, int maxWidth) {
    if (fm.stringWidth(s) <= maxWidth) {
      return s;
    }
    String t = s;
    while (t.length() > 1 && fm.stringWidth(t + "…") > maxWidth) {
      t = t.substring(0, t.length() - 1);
    }
    return t + "…";
  }

  private static String first(Set<String> available, String fallback, String... wanted) {
    for (String w : wanted) {
      if (available.contains(w)) {
        return w;
      }
    }
    return fallback;
  }
}
