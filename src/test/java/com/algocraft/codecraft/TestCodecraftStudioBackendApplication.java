package com.algocraft.codecraft;

import org.springframework.boot.SpringApplication;

public class TestCodecraftStudioBackendApplication {

  public static void main(String[] args) {
    SpringApplication.from(CodecraftStudioBackendApplication::main)
        .with(TestcontainersConfiguration.class)
        .run(args);
  }
}
