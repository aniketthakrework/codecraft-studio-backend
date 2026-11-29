package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Hand edits to the YouTube metadata (limits follow YouTube's: title 100, description 5,000).
 *
 * @param description body only; chapters, sources and hashtags are appended automatically
 */
public record UpdateMetadataRequest(
    @NotNull Long version,
    @NotBlank @Size(max = 100) String title,
    @NotBlank @Size(max = 4000) String description,
    @NotNull @Size(max = 40) List<@NotBlank @Size(max = 100) String> tags,
    @NotNull @Size(max = 15) List<@NotBlank @Pattern(regexp = "#\\S+", message = "must start with # and have no spaces") String> hashtags,
    boolean includeChapters,
    boolean includeSources) {}
