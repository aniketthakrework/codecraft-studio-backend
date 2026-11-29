package com.algocraft.codecraft.service.research;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Offline pages for development and tests: {@code classpath:fake-web/pages.json} maps URL → title
 * and text. Unknown URLs behave like a 404, so broken-link handling can be exercised too.
 */
public class FakeWebPageFetcher implements WebPageFetcher {

  private final Map<String, Page> pages;

  public FakeWebPageFetcher(JsonMapper json) {
    try (InputStream in = new ClassPathResource("fake-web/pages.json").getInputStream()) {
      this.pages = json.readValue(in, new TypeReference<Map<String, Page>>() {});
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot load fake-web/pages.json", e);
    }
  }

  @Override
  public FetchedPage fetch(URI url) {
    Page page = pages.get(url.toString());
    if (page == null) {
      return FetchedPage.failed(404, "HTTP 404");
    }
    return new FetchedPage(true, 200, page.title(), page.text(), null);
  }

  record Page(String title, String text) {}
}
