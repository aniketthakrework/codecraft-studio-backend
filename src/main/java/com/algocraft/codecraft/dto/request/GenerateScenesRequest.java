package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.Size;

/**
 * @param instructions optional guidance, e.g. "more code demos, no presenter"
 */
public record GenerateScenesRequest(@Size(max = 2000) String instructions) {}
