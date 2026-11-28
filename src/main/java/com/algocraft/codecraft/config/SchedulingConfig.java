package com.algocraft.codecraft.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables {@code @Scheduled} (the job worker's poll loop). */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
