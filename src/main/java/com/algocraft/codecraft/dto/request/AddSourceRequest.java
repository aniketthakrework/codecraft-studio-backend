package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.SourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A page the editor wants the next research run to read. Any public http(s) URL is accepted. */
public record AddSourceRequest(
    @NotBlank @Size(max = 2000) String url,
    @Size(max = 500) String title,
    SourceType sourceType,
    @Size(max = 1000) String reason) {}
