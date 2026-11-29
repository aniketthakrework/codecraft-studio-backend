package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.VoiceProfileRequest;
import com.algocraft.codecraft.dto.response.VoiceProfileResponse;
import com.algocraft.codecraft.service.VoiceProfileService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Narrator voice profiles. */
@Tag(name = "Voice profiles")
@RestController
@RequestMapping("/api/v1/voice-profiles")
public class VoiceProfileController {

  private final VoiceProfileService service;

  public VoiceProfileController(VoiceProfileService service) {
    this.service = service;
  }

  @GetMapping
  public List<VoiceProfileResponse> list() {
    return service.list();
  }

  @PostMapping
  public ResponseEntity<VoiceProfileResponse> create(@Valid @RequestBody VoiceProfileRequest request) {
    return ResponseEntity.status(201).body(service.create(request));
  }

  @PutMapping("/{id}")
  public VoiceProfileResponse update(
      @PathVariable UUID id, @Valid @RequestBody VoiceProfileRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
