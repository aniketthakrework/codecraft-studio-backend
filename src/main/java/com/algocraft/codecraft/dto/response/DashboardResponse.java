package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.enums.ProjectStatus;
import java.util.List;
import java.util.Map;

public record DashboardResponse(
    long totalProjects,
    long drafts,
    long inProduction,
    long awaitingApproval,
    long completed,
    long failed,
    Map<ProjectStatus, Long> byStatus,
    List<ProjectResponse> recentProjects) {}
