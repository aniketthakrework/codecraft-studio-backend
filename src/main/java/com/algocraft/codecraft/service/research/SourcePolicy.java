package com.algocraft.codecraft.service.research;

import com.algocraft.codecraft.config.ResearchProperties;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Decides which URLs may be read. AI-proposed URLs must be on the allow-list of authoritative
 * domains; any URL that is downloaded (AI or manual) must point at a public host, so the app can
 * never be steered into reading its own machine or local network.
 */
@Component
public class SourcePolicy {

  private final List<String> allowedDomains;

  public SourcePolicy(ResearchProperties properties) {
    this.allowedDomains =
        properties.allowedDomains().stream().map(d -> d.toLowerCase(Locale.ROOT).strip()).toList();
  }

  /** Parses and normalises a user- or AI-supplied URL; returns null when it is not http(s). */
  public static URI parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      URI uri = new URI(raw.strip()).normalize();
      String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
      if (!scheme.equals("http") && !scheme.equals("https") || uri.getHost() == null) {
        return null;
      }
      return uri;
    } catch (Exception e) {
      return null;
    }
  }

  /** Allow-listed domain (or subdomain); GitHub only for the openjdk organisation. */
  public boolean isAllowedForAi(URI uri) {
    if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) {
      return false;
    }
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    boolean domainOk =
        allowedDomains.stream().anyMatch(d -> host.equals(d) || host.endsWith("." + d));
    if (!domainOk) {
      return false;
    }
    if (host.equals("github.com") || host.equals("raw.githubusercontent.com")) {
      String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
      return path.startsWith("/openjdk/");
    }
    return true;
  }

  /** True when every address the host resolves to is public (not loopback, private or link-local). */
  public boolean isPublicHost(URI uri) {
    if (uri == null || uri.getHost() == null) {
      return false;
    }
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")) {
      return false;
    }
    try {
      for (InetAddress address : InetAddress.getAllByName(host)) {
        if (address.isLoopbackAddress()
            || address.isSiteLocalAddress()
            || address.isLinkLocalAddress()
            || address.isAnyLocalAddress()
            || address.isMulticastAddress()) {
          return false;
        }
      }
      return true;
    } catch (UnknownHostException e) {
      return false;
    }
  }
}
