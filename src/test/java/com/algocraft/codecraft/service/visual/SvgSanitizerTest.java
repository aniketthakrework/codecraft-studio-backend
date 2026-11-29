package com.algocraft.codecraft.service.visual;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SvgSanitizerTest {

  @Test
  void removesScriptsHandlersEmbedsAndExternalReferences() {
    String dirty =
        """
        <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" onload="alert(1)">
          <script>alert(1)</script>
          <style>@import url(https://evil.example/x.css); .a{fill:red}</style>
          <defs><linearGradient id="g"><stop offset="0" stop-color="#fff"/></linearGradient></defs>
          <rect width="10" height="10" fill="url(#g)" onclick="steal()"/>
          <rect width="5" height="5" style="fill:url(https://evil.example/p.svg#x)"/>
          <image href="https://evil.example/cat.png"/>
          <use xlink:href="https://evil.example/s.svg#a"/>
          <use href="#g"/>
          <foreignObject><div>html</div></foreignObject>
          <a href="javascript:alert(1)"><text>link</text></a>
        </svg>
        """;
    String clean = SvgSanitizer.sanitize(dirty);

    assertThat(clean)
        .doesNotContain("script", "alert", "onload", "onclick", "evil.example", "foreignObject", "<image")
        .contains("fill=\"url(#g)\"", "href=\"#g\"", "<text>link</text>")
        .contains("viewBox=\"0 0 1920 1080\"", "width=\"1920\"", "height=\"1080\"");
  }

  @Test
  void rejectsDoctypesSoEntitiesCannotReadFiles() {
    String xxe =
        """
        <?xml version="1.0"?>
        <!DOCTYPE svg [<!ENTITY x SYSTEM "file:///etc/passwd">]>
        <svg xmlns="http://www.w3.org/2000/svg"><text>&x;</text></svg>
        """;
    assertThatThrownBy(() -> SvgSanitizer.sanitize(xxe))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsNonSvgAndBrokenMarkup() {
    assertThatThrownBy(() -> SvgSanitizer.sanitize("<html><body/></html>"))
        .hasMessageContaining("not <svg>");
    assertThatThrownBy(() -> SvgSanitizer.sanitize("<svg><rect></svg>"))
        .hasMessageContaining("not well-formed");
    assertThatThrownBy(() -> SvgSanitizer.sanitize(" ")).hasMessageContaining("empty");
  }

  @Test
  void acceptsMarkdownFencedSvgAndKeepsAnExistingViewBox() {
    String out =
        SvgSanitizer.sanitize(
            "```svg\n<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 50\"><rect/></svg>\n```");
    assertThat(out).contains("viewBox=\"0 0 100 50\"");
  }
}
