package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.request.VoiceProfileRequest;
import com.algocraft.codecraft.dto.response.VoiceProfileResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.VoiceProfile;
import com.algocraft.codecraft.repository.VoiceProfileRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Narrator voices. Exactly one profile is the default; it cannot be deleted. */
@Service
@Transactional(readOnly = true)
public class VoiceProfileService {

  private final VoiceProfileRepository profiles;

  public VoiceProfileService(VoiceProfileRepository profiles) {
    this.profiles = profiles;
  }

  public List<VoiceProfileResponse> list() {
    return profiles.findAllByOrderByCreatedAtAsc().stream().map(VoiceProfileResponse::from).toList();
  }

  @Transactional
  public VoiceProfileResponse create(VoiceProfileRequest request) {
    VoiceProfile profile =
        profiles.saveAndFlush(
            new VoiceProfile(
                request.name(), request.voiceId(), request.modelId(), request.settings()));
    if (request.makeDefault() || profiles.findFirstByDefaultProfileTrue().isEmpty()) {
      makeDefault(profile);
    }
    return VoiceProfileResponse.from(profile);
  }

  @Transactional
  public VoiceProfileResponse update(UUID id, VoiceProfileRequest request) {
    VoiceProfile profile = require(id);
    ConflictException.requireVersion(request.version(), profile.getVersion(), "Voice profile");
    profile.update(request.name(), request.voiceId(), request.modelId(), request.settings());
    if (request.makeDefault() && !profile.isDefaultProfile()) {
      makeDefault(profile);
    }
    return VoiceProfileResponse.from(profiles.saveAndFlush(profile));
  }

  @Transactional
  public void delete(UUID id) {
    VoiceProfile profile = require(id);
    if (profile.isDefaultProfile()) {
      throw new ConflictException("The default voice profile cannot be deleted; make another one default first");
    }
    profiles.delete(profile);
  }

  /** The given profile, or the default when {@code id} is null. */
  public VoiceProfile resolve(UUID id) {
    if (id != null) {
      return require(id);
    }
    return profiles
        .findFirstByDefaultProfileTrue()
        .orElseThrow(() -> new ConflictException("No default voice profile; create one first"));
  }

  /** Clears the old default first: the database allows only one default at a time. */
  private void makeDefault(VoiceProfile profile) {
    profiles
        .findFirstByDefaultProfileTrue()
        .filter(p -> !p.getId().equals(profile.getId()))
        .ifPresent(
            old -> {
              old.markDefault(false);
              profiles.saveAndFlush(old);
            });
    profile.markDefault(true);
    profiles.saveAndFlush(profile);
  }

  private VoiceProfile require(UUID id) {
    return profiles.findById(id).orElseThrow(() -> new ResourceNotFoundException("Voice profile", id));
  }
}
