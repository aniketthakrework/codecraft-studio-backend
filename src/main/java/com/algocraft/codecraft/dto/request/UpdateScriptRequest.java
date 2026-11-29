package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.ScriptSectionKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Hand edits to the current script version.
 *
 * @param version optimistic-locking version of the script version being edited
 * @param changeNote optional note shown in the version history
 */
public record UpdateScriptRequest(
    @NotNull Long version,
    @NotBlank @Size(max = 300) String title,
    @NotEmpty @Size(max = 40) List<@Valid @NotNull Section> sections,
    @Size(max = 500) String changeNote) {

  public record Section(
      @NotNull ScriptSectionKind kind,
      @NotBlank @Size(max = 200) String heading,
      @NotBlank @Size(max = 12000) String narration,
      @Size(max = 50) List<@NotNull UUID> factIds) {}
}
