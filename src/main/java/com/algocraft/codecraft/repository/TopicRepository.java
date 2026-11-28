package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.Topic;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TopicRepository extends JpaRepository<Topic, UUID> {}
