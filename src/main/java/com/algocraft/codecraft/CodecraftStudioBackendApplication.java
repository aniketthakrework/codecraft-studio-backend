package com.algocraft.codecraft;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CodecraftStudioBackendApplication {
  public static void main(String[] args) {
    SpringApplication.run(CodecraftStudioBackendApplication.class, args);
  }
}
