package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.VerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Mark a fact VERIFIED or REJECTED (or back to PENDING), with an optional note. */
public record ReviewFactRequest(@NotNull VerificationStatus status, @Size(max = 2000) String note) {}
