package com.algocraft.codecraft.service.visual;

import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import org.apache.batik.transcoder.SVGAbstractTranscoder;
import org.apache.batik.transcoder.TranscoderException;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.ImageTranscoder;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.springframework.stereotype.Component;

/**
 * SVG → 1920×1080 PNG with Apache Batik. Input must come from {@link SvgSanitizer}; external
 * resources and scripts are additionally disabled in the transcoder.
 */
@Component
public class SvgRasterizer {

  /** Sanitises, then renders. Throws {@link IllegalArgumentException} for unusable SVG. */
  public Frame render(String svg, double atFraction, String caption) {
    String safe = SvgSanitizer.sanitize(svg);
    return new Frame(rasterize(safe), atFraction, caption, safe);
  }

  byte[] rasterize(String safeSvg) {
    PNGTranscoder transcoder = new PNGTranscoder();
    transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_WIDTH, (float) VisualStyleGuide.WIDTH);
    transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_HEIGHT, (float) VisualStyleGuide.HEIGHT);
    transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_ALLOW_EXTERNAL_RESOURCES, Boolean.FALSE);
    transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_EXECUTE_ONLOAD, Boolean.FALSE);
    transcoder.addTranscodingHint(
        ImageTranscoder.KEY_BACKGROUND_COLOR, VisualStyleGuide.BACKGROUND);
    TranscoderInput input = new TranscoderInput(new StringReader(safeSvg));
    input.setURI("file:///codecraft/visual.svg");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try {
      transcoder.transcode(input, new TranscoderOutput(out));
    } catch (TranscoderException | RuntimeException e) {
      throw new IllegalArgumentException("SVG could not be rendered: " + e.getMessage(), e);
    }
    return out.toByteArray();
  }
}
