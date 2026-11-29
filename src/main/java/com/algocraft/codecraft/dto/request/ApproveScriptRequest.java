package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Approve the current script version.
 *
 * @param version optimistic-locking version of what the reviewer read
 */
public record ApproveScriptRequest(@NotNull Long version) {}
