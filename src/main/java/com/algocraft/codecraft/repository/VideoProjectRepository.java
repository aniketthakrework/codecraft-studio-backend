package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface VideoProjectRepository
    extends JpaRepository<VideoProject, UUID>, JpaSpecificationExecutor<VideoProject> {

  @Query("select p.status as status, count(p) as count from VideoProject p group by p.status")
  List<StatusCount> countByStatus();

  List<VideoProject> findTop5ByOrderByUpdatedAtDesc();

  boolean existsByTopic_IdAndIdNot(UUID topicId, UUID projectId);

  interface StatusCount {
    ProjectStatus getStatus();

    long getCount();
  }
}
