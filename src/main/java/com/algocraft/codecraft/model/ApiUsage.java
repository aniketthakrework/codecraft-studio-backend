package com.algocraft.codecraft.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** One billable call to an AI provider, with token counts and estimated cost in USD. */
@Entity
@Table(name = "api_usage")
public class ApiUsage extends BaseEntity {

  @Column(name = "project_id")
  private UUID projectId;

  @Column(name = "job_id")
  private UUID jobId;

  @Column(nullable = false, length = 30)
  private String provider;

  @Column(nullable = false, length = 100)
  private String operation;

  @Column(nullable = false, length = 100)
  private String model;

  @Column(name = "prompt_name", length = 100)
  private String promptName;

  @Column(name = "prompt_version")
  private Integer promptVersion;

  @Column(name = "input_units", nullable = false)
  private long inputUnits;

  @Column(name = "output_units", nullable = false)
  private long outputUnits;

  @Column(name = "estimated_cost", nullable = false, precision = 14, scale = 6)
  private BigDecimal estimatedCost;

  protected ApiUsage() {}

  public ApiUsage(
      UUID projectId,
      UUID jobId,
      String provider,
      String operation,
      String model,
      String promptName,
      Integer promptVersion,
      long inputUnits,
      long outputUnits,
      BigDecimal estimatedCost) {
    this.projectId = projectId;
    this.jobId = jobId;
    this.provider = provider;
    this.operation = operation;
    this.model = model;
    this.promptName = promptName;
    this.promptVersion = promptVersion;
    this.inputUnits = inputUnits;
    this.outputUnits = outputUnits;
    this.estimatedCost = estimatedCost;
  }

  public UUID getProjectId() {
    return projectId;
  }

  public UUID getJobId() {
    return jobId;
  }

  public String getProvider() {
    return provider;
  }

  public String getOperation() {
    return operation;
  }

  public String getModel() {
    return model;
  }

  public String getPromptName() {
    return promptName;
  }

  public Integer getPromptVersion() {
    return promptVersion;
  }

  public long getInputUnits() {
    return inputUnits;
  }

  public long getOutputUnits() {
    return outputUnits;
  }

  public BigDecimal getEstimatedCost() {
    return estimatedCost;
  }
}
