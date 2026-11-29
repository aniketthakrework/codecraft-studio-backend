package com.algocraft.codecraft.service.visual;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.Random;

/**
 * Offline stand-in for an image model: abstract shapes on a gradient, seeded by the prompt so the
 * same prompt gives the same picture. No text, like a real illustration should be.
 */
public class FakeImageGenerationProvider implements ImageGenerationProvider {

  private static final Color[] PALETTE = {
    VisualStyleGuide.PRIMARY, VisualStyleGuide.SUCCESS, VisualStyleGuide.WARN, new Color(0xc084fc)
  };

  @Override
  public String name() {
    return "fake";
  }

  @Override
  public String model() {
    return "fake-image";
  }

  @Override
  public boolean isFree() {
    return true;
  }

  @Override
  public GeneratedImage generate(String prompt) {
    Random random = new Random(prompt.hashCode());
    BufferedImage img = new BufferedImage(1536, 1024, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setPaint(new GradientPaint(0, 0, new Color(0x1b2140), 1536, 1024, VisualStyleGuide.BACKGROUND));
    g.fillRect(0, 0, 1536, 1024);
    for (int i = 0; i < 14; i++) {
      Color c = PALETTE[random.nextInt(PALETTE.length)];
      g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 40 + random.nextInt(80)));
      int size = 80 + random.nextInt(420);
      int x = random.nextInt(1536) - size / 2;
      int y = random.nextInt(1024) - size / 2;
      if (random.nextBoolean()) {
        g.fillOval(x, y, size, size);
      } else {
        g.fillRoundRect(x, y, size, (int) (size * 0.6), 40, 40);
      }
    }
    g.dispose();
    return new GeneratedImage(CardRenderer.png(img), model(), BigDecimal.ZERO);
  }
}
