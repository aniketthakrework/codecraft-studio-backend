package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.VoiceProfile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VoiceProfileRepository extends JpaRepository<VoiceProfile, UUID> {

  List<VoiceProfile> findAllByOrderByCreatedAtAsc();

  Optional<VoiceProfile> findFirstByDefaultProfileTrue();
}
