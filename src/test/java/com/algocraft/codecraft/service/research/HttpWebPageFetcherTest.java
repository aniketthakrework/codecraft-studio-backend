package com.algocraft.codecraft.service.research;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

class HttpWebPageFetcherTest {

  @Test
  void extractsMainContentAndDropsChrome() {
    String html =
        """
        <html><head><title>HashMap (Java SE 21)</title><script>var x=1;</script></head>
        <body>
          <header>Site header</header>
          <nav>Overview Package Class</nav>
          <main><h1>Class HashMap</h1><p>Permits null values and the null key.</p></main>
          <footer>Copyright</footer>
        </body></html>
        """;

    var page = HttpWebPageFetcher.extractHtml(html, "https://docs.oracle.com/x", 200);

    assertThat(page.ok()).isTrue();
    assertThat(page.title()).isEqualTo("HashMap (Java SE 21)");
    assertThat(page.text()).isEqualTo("Class HashMap Permits null values and the null key.");
  }

  @Test
  void pageWithoutTextIsNotUsable() {
    var page = HttpWebPageFetcher.extractHtml("<html><body><script>1</script></body></html>", "x", 200);
    assertThat(page.ok()).isFalse();
  }

  @Test
  void rewritesGithubBlobUrlsToRawFiles() {
    URI raw =
        HttpWebPageFetcher.toRawGithub(
            URI.create(
                "https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/HashMap.java"));
    assertThat(raw)
        .hasToString(
            "https://raw.githubusercontent.com/openjdk/jdk/master/src/java.base/share/classes/java/util/HashMap.java");
    assertThat(HttpWebPageFetcher.toRawGithub(URI.create("https://openjdk.org/jeps/180")))
        .hasToString("https://openjdk.org/jeps/180");
  }
}
