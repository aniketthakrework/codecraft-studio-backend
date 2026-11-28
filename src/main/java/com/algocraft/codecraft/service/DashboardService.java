package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.response.DashboardResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {

  private final VideoProjectRepository projects;

  public DashboardService(VideoProjectRepository projects) {
    this.projects = projects;
  }

  private static long sum(Map<ProjectStatus, Long> byStatus, Predicate<ProjectStatus> filter) {
    return byStatus.entrySet().stream()
        .filter(e -> filter.test(e.getKey()))
        .mapToLong(Map.Entry::getValue)
        .sum();
  }

  public DashboardResponse summary() {
    Map<ProjectStatus, Long> byStatus = new EnumMap<>(ProjectStatus.class);
    for (ProjectStatus s : ProjectStatus.values()) {
      byStatus.put(s, 0L);
    }
    projects.countByStatus().forEach(c -> byStatus.put(c.getStatus(), c.getCount()));

    return new DashboardResponse(
        sum(byStatus, s -> true),
        byStatus.get(ProjectStatus.DRAFT),
        sum(byStatus, ProjectStatus::isInProduction),
        sum(byStatus, ProjectStatus::isAwaitingApproval),
        sum(byStatus, ProjectStatus::isCompleted),
        byStatus.get(ProjectStatus.FAILED),
        byStatus,
        projects.findTop5ByOrderByUpdatedAtDesc().stream().map(ProjectResponse::from).toList());
  }
}
