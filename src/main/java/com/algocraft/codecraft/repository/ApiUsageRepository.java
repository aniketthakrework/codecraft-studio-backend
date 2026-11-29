package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.ApiUsage;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ApiUsageRepository extends JpaRepository<ApiUsage, UUID> {

  @Query("select coalesce(sum(u.estimatedCost), 0) from ApiUsage u where u.createdAt >= :since")
  BigDecimal totalCostSince(Instant since);

  @Query("select coalesce(sum(u.estimatedCost), 0) from ApiUsage u where u.projectId = :projectId")
  BigDecimal totalCostForProject(UUID projectId);

  @Query("select distinct u.provider from ApiUsage u where u.projectId = :projectId order by u.provider")
  List<String> providersForProject(UUID projectId);

  @Query(
      """
      select u.provider as provider, u.operation as operation, count(u) as calls,
             sum(u.inputUnits) as inputUnits, sum(u.outputUnits) as outputUnits,
             sum(u.estimatedCost) as cost
        from ApiUsage u
       where u.createdAt >= :since
       group by u.provider, u.operation
       order by sum(u.estimatedCost) desc, count(u) desc
      """)
  List<OperationUsage> summarizeSince(Instant since);

  interface OperationUsage {
    String getProvider();

    String getOperation();

    long getCalls();

    long getInputUnits();

    long getOutputUnits();

    BigDecimal getCost();
  }
}
