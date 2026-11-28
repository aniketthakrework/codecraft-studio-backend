package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.Channel;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelRepository extends JpaRepository<Channel, UUID> {

  boolean existsByNameIgnoreCase(String name);

  boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

  /** The default channel for a single-channel setup: the first one created. */
  Optional<Channel> findFirstByOrderByCreatedAtAsc();
}
