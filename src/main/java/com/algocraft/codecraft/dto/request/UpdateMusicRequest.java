package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

/** Change music settings; null fields are left as they are. */
public record UpdateMusicRequest(
    @DecimalMin("0") @DecimalMax("1") Double volume, @Size(max = 500) String license) {}
