package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.model.enums.JobType;
import java.util.Map;
import java.util.UUID;

/** Immutable view of a claimed job, handed to its handler. */
public record JobSnapshot(
    UUID id, JobType type, UUID projectId, Map<String, Object> payload, int attempt, int maxAttempts) {}
