package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.dto.request.ChannelRequest;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.repository.ChannelRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChannelServiceTest {

  @Mock ChannelRepository repository;

  @InjectMocks ChannelService service;

  private static ChannelRequest request(String name, Long version) {
    return new ChannelRequest(name, "https://youtube.com/@x", null, null, "en", version);
  }

  @Test
  void createTrimsNameAndSaves() {
    when(repository.existsByNameIgnoreCase("Algo Craft")).thenReturn(false);
    when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

    var response = service.create(request(" Algo Craft ", null));

    assertThat(response.name()).isEqualTo("Algo Craft");
    assertThat(response.defaultLanguage()).isEqualTo("en");
  }

  @Test
  void createRejectsDuplicateName() {
    when(repository.existsByNameIgnoreCase("Algo Craft")).thenReturn(true);

    assertThatThrownBy(() -> service.create(request("Algo Craft", null)))
        .isInstanceOf(ConflictException.class);
    verify(repository, never()).saveAndFlush(any());
  }

  @Test
  void updateRejectsStaleVersion() {
    UUID id = UUID.randomUUID();
    when(repository.findById(id)).thenReturn(Optional.of(new Channel("A", null, null, null, "en")));

    assertThatThrownBy(() -> service.update(id, request("A", 5L)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void getUnknownChannelThrowsNotFound() {
    UUID id = UUID.randomUUID();
    when(repository.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.get(id)).isInstanceOf(ResourceNotFoundException.class);
  }
}
