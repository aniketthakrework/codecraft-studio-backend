package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.algocraft.codecraft.dto.response.MetadataResponse;
import com.algocraft.codecraft.model.PublishMetadata;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublishingRulesTest {

  @Test
  void assemblesDescriptionWithChaptersSourcesAndHashtags() {
    PublishMetadata m = metadata();
    String full =
        PublishingService.fullDescription(
            m,
            List.of(
                new MetadataResponse.Chapter("0:00", 0, "Hook"),
                new MetadataResponse.Chapter("0:31", 31_000, "Introduction"),
                new MetadataResponse.Chapter("1:22", 82_000, "Buckets")),
            List.of(new MetadataResponse.Source("HashMap (Java SE 21)", "https://docs.oracle.com/x")));

    assertThat(full)
        .isEqualTo(
            """
            Learn how HashMap works.

            Chapters
            0:00 Hook
            0:31 Introduction
            1:22 Buckets

            Sources
            - HashMap (Java SE 21): https://docs.oracle.com/x

            #Java #HashMap""");
  }

  @Test
  void chaptersAndSourcesCanBeLeftOut() {
    PublishMetadata m = metadata();
    m.edit("T", "Body.", List.of(), List.of(), false, false);
    String full =
        PublishingService.fullDescription(
            m,
            List.of(new MetadataResponse.Chapter("0:00", 0, "Hook")),
            List.of(new MetadataResponse.Source("S", "https://x")));
    assertThat(full).isEqualTo("Body.");
  }

  @Test
  void warnsAboutYouTubeLimits() {
    PublishMetadata m = metadata();
    m.edit("x".repeat(80), "Body", List.of("t".repeat(300), "u".repeat(300)), List.of("#A"), true, true);
    assertThat(PublishingService.warnings(m, List.of(), "short"))
        .anyMatch(w -> w.contains("70 characters"))
        .anyMatch(w -> w.contains("500-character"))
        .anyMatch(w -> w.contains("3 chapters"));
  }

  @Test
  void formatsTimestampsAndCleansTags() {
    assertThat(PublishingService.timestamp(65_000, 600_000)).isEqualTo("1:05");
    assertThat(PublishingService.timestamp(3_725_000, 4_000_000)).isEqualTo("1:02:05");
    assertThat(PublishingService.clean(List.of(" java hashmap ", "Java HashMap", "a,b", " "), false))
        .containsExactly("java hashmap", "a b");
  }

  @Test
  void slugsFolderNames() {
    assertThat(ExportService.slug("How Java HashMap Works Internally")).isEqualTo("how-java-hashmap-works-internally");
    assertThat(ExportService.slug("Café — déjà vu?!")).isEqualTo("cafe-deja-vu");
    assertThat(ExportService.slug("???")).isEqualTo("video");
  }

  private static PublishMetadata metadata() {
    PublishMetadata m = new PublishMetadata(UUID.randomUUID());
    m.applyGenerated(
        List.of("How HashMap works"), "Learn how HashMap works.", List.of("java"), List.of("#Java", "#HashMap"), null);
    return m;
  }
}
