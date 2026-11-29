package com.algocraft.codecraft.service.research;

import static org.assertj.core.api.Assertions.assertThat;

import com.algocraft.codecraft.config.ResearchProperties;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class SourcePolicyTest {

  private final SourcePolicy policy =
      new SourcePolicy(
          new ResearchProperties(
              ResearchProperties.Fetcher.FAKE,
              6,
              6000,
              20000,
              2_000_000,
              Duration.ofSeconds(5),
              List.of("docs.oracle.com", "openjdk.org", "github.com", "raw.githubusercontent.com")));

  @Test
  void allowsListedDomainsAndSubdomainsOverHttps() {
    assertThat(policy.isAllowedForAi(uri("https://docs.oracle.com/en/java/javase/21/"))).isTrue();
    assertThat(policy.isAllowedForAi(uri("https://bugs.openjdk.org/browse/JDK-1"))).isTrue();
  }

  @Test
  void rejectsOtherDomainsLookalikesAndPlainHttp() {
    assertThat(policy.isAllowedForAi(uri("https://www.example-tutorials.com/hashmap"))).isFalse();
    assertThat(policy.isAllowedForAi(uri("https://docs.oracle.com.evil.io/x"))).isFalse();
    assertThat(policy.isAllowedForAi(uri("https://notopenjdk.org/x"))).isFalse();
    assertThat(policy.isAllowedForAi(uri("http://docs.oracle.com/x"))).isFalse();
  }

  @Test
  void allowsGithubOnlyForTheOpenjdkOrganisation() {
    assertThat(policy.isAllowedForAi(uri("https://github.com/openjdk/jdk/blob/master/README.md")))
        .isTrue();
    assertThat(policy.isAllowedForAi(uri("https://github.com/someone/jdk-fork/blob/main/x.java")))
        .isFalse();
  }

  @Test
  void blocksLoopbackPrivateAndLocalHosts() {
    assertThat(policy.isPublicHost(uri("http://localhost:8080/actuator"))).isFalse();
    assertThat(policy.isPublicHost(uri("http://127.0.0.1/"))).isFalse();
    assertThat(policy.isPublicHost(uri("http://192.168.1.10/admin"))).isFalse();
    assertThat(policy.isPublicHost(uri("http://10.0.0.5/"))).isFalse();
    assertThat(policy.isPublicHost(uri("http://169.254.169.254/latest/meta-data"))).isFalse();
    assertThat(policy.isPublicHost(uri("http://printer.local/"))).isFalse();
  }

  @Test
  void parseAcceptsOnlyHttpUrls() {
    assertThat(SourcePolicy.parse("https://openjdk.org/jeps/180")).isNotNull();
    assertThat(SourcePolicy.parse("ftp://example.com/file")).isNull();
    assertThat(SourcePolicy.parse("javascript:alert(1)")).isNull();
    assertThat(SourcePolicy.parse("not a url")).isNull();
    assertThat(SourcePolicy.parse("  ")).isNull();
  }

  private static URI uri(String s) {
    return URI.create(s);
  }
}
