package com.algocraft.codecraft.service.visual;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class VisualRenderingTest {

  private final SvgRasterizer rasterizer = new SvgRasterizer();
  private final CardRenderer cards = new CardRenderer();

  @Test
  void rendersTheCannedDiagramToAFullHdPng() throws IOException {
    String svg;
    try (InputStream in = getClass().getResourceAsStream("/fake-ai/visual.diagram.json")) {
      svg = JsonMapper.builder().build().readTree(in).path("svg").asString();
    }
    Frame frame = rasterizer.render(svg, 0, "buckets");

    BufferedImage img = decode(frame.png());
    assertThat(img.getWidth()).isEqualTo(1920);
    assertThat(img.getHeight()).isEqualTo(1080);
    // Bucket 5 is drawn in the primary colour (#7c9cff) at x≈690, y≈620.
    assertThat(img.getRGB(690, 620) & 0xffffff).isEqualTo(0x7c9cff);
    assertThat(frame.svg()).contains("viewBox");
  }

  @Test
  void unusableSvgIsReported() {
    assertThatThrownBy(() -> rasterizer.render("<svg><g></svg>", 0, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void drawsCodeAndTitleCards() throws IOException {
    Frame code =
        cards.codeCard(
            "put, step by step",
            "Map<String, Integer> counts = new HashMap<>();\ncounts.put(\"apple\", 1); // bucket 5",
            "java");
    assertThat(decode(code.png()).getWidth()).isEqualTo(1920);
    assertThat(code.caption()).contains("put, step by step");
    // Kept under target/ for a quick look at the rendering.
    java.nio.file.Path samples = java.nio.file.Path.of("target", "visual-samples");
    java.nio.file.Files.createDirectories(samples);
    java.nio.file.Files.write(samples.resolve("code-card.png"), code.png());

    Frame title = cards.titleCard("Presenter — placeholder", "Cold open", "Host on camera.", "Algo Craft");
    assertThat(decode(title.png()).getHeight()).isEqualTo(1080);
  }

  @Test
  void drawsAThumbnailWithAndWithoutAFeaturedFrame() throws IOException {
    byte[] frame = cards.codeCard("Buckets", "int i = hash & 15;", "java").png();
    BufferedImage thumb = decode(cards.thumbnail("How HashMap really works", "Algo Craft by Aniket", frame));
    assertThat(thumb.getWidth()).isEqualTo(1280);
    assertThat(thumb.getHeight()).isEqualTo(720);
    assertThat(decode(cards.thumbnail("A very long headline that needs to shrink to fit on three lines", null, null)).getWidth())
        .isEqualTo(1280);
    java.nio.file.Files.write(java.nio.file.Path.of("target", "visual-samples", "thumbnail.png"),
        cards.thumbnail("How HashMap really works", "Algo Craft by Aniket", frame));
  }

  @Test
  void coversAnyImageOntoTheCanvas() throws IOException {
    byte[] art = new FakeImageGenerationProvider().generate("a key falling into a bucket").image();
    assertThat(decode(art).getWidth()).isEqualTo(1536);
    BufferedImage fitted = decode(cards.cover(art));
    assertThat(fitted.getWidth()).isEqualTo(1920);
    assertThat(fitted.getHeight()).isEqualTo(1080);
  }

  private static BufferedImage decode(byte[] png) throws IOException {
    return ImageIO.read(new ByteArrayInputStream(png));
  }
}
