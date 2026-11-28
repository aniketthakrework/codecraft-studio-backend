package com.algocraft.codecraft.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

  @Bean
  OpenAPI codecraftOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("CodeCraft Studio API")
                .description("Local-first video production API for Algo Craft by Aniket")
                .version("v1"));
  }
}
