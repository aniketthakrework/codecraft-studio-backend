package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record JobResponse(
    UUID id,
    UUID projectId,
    JobType type,
    JobStatus status,
    int progress,
    String progressMessage,
    int attempts,
    int maxAttempts,
    boolean cancelRequested,
    Map<String, Object> result,
    String errorMessage,
    Instant runAfter,
    Instant createdAt,
    Instant startedAt,
    Instant completedAt,
    Instant updatedAt) {

  public static JobResponse from(WorkflowJob j) {
    return new JobResponse(
        j.getId(),
        j.getProjectId(),
        j.getJobType(),
        j.getStatus(),
        j.getProgress(),
        j.getProgressMessage(),
        j.getAttempts(),
        j.getMaxAttempts(),
        j.isCancelRequested(),
        j.getResult(),
        j.getErrorMessage(),
        j.getRunAfter(),
        j.getCreatedAt(),
        j.getStartedAt(),
        j.getCompletedAt(),
        j.getUpdatedAt());
  }
}
