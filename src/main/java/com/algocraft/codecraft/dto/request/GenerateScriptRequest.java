package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Ask the AI for a script. Without {@code sectionIndex} the whole script is (re)written; with it,
 * only that section of the current version is rewritten.
 *
 * @param sectionIndex 0-based section of the current version to rewrite
 * @param instructions optional guidance, e.g. "shorter, add a real-world analogy"
 */
public record GenerateScriptRequest(@Min(0) Integer sectionIndex, @Size(max = 2000) String instructions) {}
