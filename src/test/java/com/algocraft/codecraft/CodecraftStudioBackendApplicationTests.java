package com.algocraft.codecraft;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Boots the full context against PostgreSQL: verifies Flyway migrations match the JPA mappings. */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "codecraft.workspace-path=target/test-workspace")
class CodecraftStudioBackendApplicationTests {

  @Test
  void contextLoads() {}
}
