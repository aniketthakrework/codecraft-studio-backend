package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.PromptTemplate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PromptTemplateRepository extends JpaRepository<PromptTemplate, UUID> {

  Optional<PromptTemplate> findByNameAndActiveTrue(String name);
}
