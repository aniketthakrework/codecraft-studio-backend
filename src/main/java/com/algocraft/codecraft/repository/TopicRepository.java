package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.Topic;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TopicRepository
    extends JpaRepository<Topic, UUID>, JpaSpecificationExecutor<Topic> {

  boolean existsByNormalizedTitle(String normalizedTitle);

  @Query("select t.normalizedTitle from Topic t where t.normalizedTitle in :titles")
  List<String> findExistingNormalizedTitles(Collection<String> titles);

  /** Most recent titles, fed to the AI so it does not propose them again. */
  @Query("select t.title from Topic t order by t.createdAt desc limit :limit")
  List<String> findRecentTitles(int limit);
}
