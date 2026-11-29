package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.ResearchFact;
import com.algocraft.codecraft.model.ResearchSource;
import com.algocraft.codecraft.model.enums.FactConfidence;
import com.algocraft.codecraft.model.enums.LinkStatus;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.SourceOrigin;
import com.algocraft.codecraft.model.enums.SourceType;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Everything the Research tab shows for a project. */
public record ResearchResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    String summary,
    List<String> outline,
    Instant completedAt,
    UUID activeJobId,
    Counts counts,
    List<Source> sources,
    List<Fact> facts) {

  public record Counts(int pending, int verified, int rejected, int sourced, int aiExplanations) {}

  public record Source(
      UUID id,
      String url,
      String title,
      SourceType sourceType,
      SourceOrigin origin,
      String reason,
      LinkStatus linkStatus,
      Integer httpStatus,
      Instant fetchedAt,
      int excerptChars,
      long factCount) {

    public static Source from(ResearchSource s, long factCount) {
      return new Source(
          s.getId(),
          s.getUrl(),
          s.getTitle(),
          s.getSourceType(),
          s.getOrigin(),
          s.getReason(),
          s.getLinkStatus(),
          s.getHttpStatus(),
          s.getFetchedAt(),
          s.getContentExcerpt() == null ? 0 : s.getContentExcerpt().length(),
          factCount);
    }
  }

  /** {@code kind} is SOURCED when the claim cites a page, AI_EXPLANATION otherwise. */
  public record Fact(
      UUID id,
      String claim,
      String explanation,
      FactConfidence confidence,
      VerificationStatus verificationStatus,
      String reviewerNote,
      UUID sourceId,
      String kind,
      long version) {

    public static Fact from(ResearchFact f) {
      return new Fact(
          f.getId(),
          f.getClaim(),
          f.getExplanation(),
          f.getConfidence(),
          f.getVerificationStatus(),
          f.getReviewerNote(),
          f.getSourceId(),
          f.getSourceId() == null ? "AI_EXPLANATION" : "SOURCED",
          f.getVersion());
    }
  }
}
