package com.algocraft.codecraft.service.research;

import com.algocraft.codecraft.config.ResearchProperties;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads pages over HTTP(S). Redirects are followed manually (max 3) so every hop is checked
 * against {@link SourcePolicy#isPublicHost}. HTML is reduced to its main readable text with jsoup;
 * GitHub "blob" pages are fetched as raw files.
 */
public class HttpWebPageFetcher implements WebPageFetcher {

  private static final Logger log = LoggerFactory.getLogger(HttpWebPageFetcher.class);
  private static final int MAX_REDIRECTS = 3;
  // Kept plain: openjdk.org's bot filter answers 403 to a UA containing "(… fetcher)".
  private static final String USER_AGENT = "CodeCraftStudio/0.1";

  private final HttpClient client;
  private final SourcePolicy policy;
  private final ResearchProperties properties;

  public HttpWebPageFetcher(SourcePolicy policy, ResearchProperties properties) {
    this.policy = policy;
    this.properties = properties;
    this.client =
        HttpClient.newBuilder()
            .connectTimeout(properties.timeout())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
  }

  @Override
  public FetchedPage fetch(URI url) {
    URI current = toRawGithub(url);
    try {
      for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
        if (!policy.isPublicHost(current)) {
          return FetchedPage.failed(null, "Host is not a public address");
        }
        HttpRequest request =
            HttpRequest.newBuilder(current)
                .timeout(properties.timeout())
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,text/plain;q=0.9,*/*;q=0.5")
                .GET()
                .build();
        HttpResponse<InputStream> response =
            client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        int status = response.statusCode();
        if (status >= 300 && status < 400) {
          try (InputStream ignored = response.body()) {
            String location = response.headers().firstValue("Location").orElse(null);
            if (location == null) {
              return FetchedPage.failed(status, "Redirect without Location");
            }
            current = current.resolve(location);
          }
          continue;
        }
        String body;
        try (InputStream in = response.body()) {
          body = new String(in.readNBytes(properties.maxPageBytes()), StandardCharsets.UTF_8);
        }
        if (status >= 400) {
          return FetchedPage.failed(status, "HTTP " + status);
        }
        String contentType =
            response.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
        return contentType.contains("html")
            ? extractHtml(body, current.toString(), status)
            : textPage(body, current, status);
      }
      return FetchedPage.failed(null, "Too many redirects");
    } catch (IOException e) {
      log.debug("Fetch failed for {}: {}", url, e.toString());
      return FetchedPage.failed(null, e.getClass().getSimpleName() + ": " + e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return FetchedPage.failed(null, "Interrupted");
    }
  }

  /** Main readable text of an HTML page: prefers main/article, drops scripts and navigation. */
  static FetchedPage extractHtml(String html, String baseUri, int status) {
    Document doc = Jsoup.parse(html, baseUri);
    doc.select("script, style, noscript, nav, header, footer, aside, form, svg").remove();
    Element main = doc.selectFirst("main, article, [role=main], .contentContainer, #content");
    String text = (main != null ? main : doc.body()).text();
    if (text.isBlank()) {
      return FetchedPage.failed(status, "Page has no readable text");
    }
    return new FetchedPage(true, status, doc.title(), text, null);
  }

  private static FetchedPage textPage(String body, URI url, int status) {
    if (body.isBlank()) {
      return FetchedPage.failed(status, "Empty response");
    }
    String path = url.getPath() == null ? "" : url.getPath();
    String name = path.substring(path.lastIndexOf('/') + 1);
    return new FetchedPage(true, status, name.isBlank() ? url.getHost() : name, body, null);
  }

  /** github.com/{org}/{repo}/blob/{ref}/{path} → raw.githubusercontent.com/{org}/{repo}/{ref}/{path}. */
  static URI toRawGithub(URI url) {
    if (!"github.com".equalsIgnoreCase(url.getHost()) || url.getPath() == null) {
      return url;
    }
    String[] parts = url.getPath().split("/", 5); // "", org, repo, "blob", ref/path
    if (parts.length == 5 && parts[3].equals("blob")) {
      return URI.create("https://raw.githubusercontent.com/" + parts[1] + "/" + parts[2] + "/" + parts[4]);
    }
    return url;
  }
}
