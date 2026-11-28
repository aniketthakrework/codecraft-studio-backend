package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.dto.response.DashboardResponse;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository.StatusCount;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

  @Mock VideoProjectRepository projects;

  @InjectMocks DashboardService service;

  private static StatusCount count(ProjectStatus status, long count) {
    return new StatusCount() {
      @Override
      public ProjectStatus getStatus() {
        return status;
      }

      @Override
      public long getCount() {
        return count;
      }
    };
  }

  @Test
  void groupsStatusCountsIntoDashboardBuckets() {
    when(projects.countByStatus())
        .thenReturn(
            List.of(
                count(ProjectStatus.DRAFT, 3),
                count(ProjectStatus.RENDERING, 1),
                count(ProjectStatus.SCRIPT_GENERATING, 2),
                count(ProjectStatus.SCRIPT_REVIEW, 1),
                count(ProjectStatus.VIDEO_REVIEW, 1),
                count(ProjectStatus.EXPORTED, 4),
                count(ProjectStatus.FAILED, 1)));
    when(projects.findTop5ByOrderByUpdatedAtDesc()).thenReturn(List.of());

    DashboardResponse summary = service.summary();

    assertThat(summary.totalProjects()).isEqualTo(13);
    assertThat(summary.drafts()).isEqualTo(3);
    assertThat(summary.inProduction()).isEqualTo(3);
    assertThat(summary.awaitingApproval()).isEqualTo(2);
    assertThat(summary.completed()).isEqualTo(4);
    assertThat(summary.failed()).isEqualTo(1);
    assertThat(summary.byStatus())
        .hasSize(ProjectStatus.values().length)
        .containsEntry(ProjectStatus.CANCELLED, 0L);
  }
}
