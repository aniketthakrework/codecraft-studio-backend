package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import java.util.UUID;

/**
 * Published (synchronously, inside the transaction) whenever a job reaches SUCCEEDED, FAILED or
 * CANCELLED — whether by the worker or by a user cancelling a queued job. Features use it to undo
 * state they set when the job was requested.
 */
public record JobFinishedEvent(UUID jobId, JobType type, UUID projectId, JobStatus status) {}
