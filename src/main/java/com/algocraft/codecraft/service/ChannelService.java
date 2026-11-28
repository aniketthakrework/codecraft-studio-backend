package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.request.ChannelRequest;
import com.algocraft.codecraft.dto.response.ChannelResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.repository.ChannelRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ChannelService {

  private final ChannelRepository repository;

  public ChannelService(ChannelRepository repository) {
    this.repository = repository;
  }

  @Transactional
  public ChannelResponse create(ChannelRequest request) {
    String name = request.name().strip();
    if (repository.existsByNameIgnoreCase(name)) {
      throw new ConflictException("A channel named '%s' already exists".formatted(name));
    }
    Channel channel =
        new Channel(
            name,
            request.channelUrl(),
            request.youtubeChannelId(),
            request.description(),
            request.defaultLanguage());
    return ChannelResponse.from(repository.saveAndFlush(channel));
  }

  public List<ChannelResponse> list() {
    return repository.findAll(Sort.by("name")).stream().map(ChannelResponse::from).toList();
  }

  public ChannelResponse get(UUID id) {
    return ChannelResponse.from(require(id));
  }

  @Transactional
  public ChannelResponse update(UUID id, ChannelRequest request) {
    Channel channel = require(id);
    ConflictException.requireVersion(request.version(), channel.getVersion(), "Channel");
    String name = request.name().strip();
    if (repository.existsByNameIgnoreCaseAndIdNot(name, id)) {
      throw new ConflictException("A channel named '%s' already exists".formatted(name));
    }
    channel.update(
        name,
        request.channelUrl(),
        request.youtubeChannelId(),
        request.description(),
        request.defaultLanguage());
    return ChannelResponse.from(repository.saveAndFlush(channel));
  }

  /** Used by other modules that need the entity itself. */
  public Channel require(UUID id) {
    return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Channel", id));
  }
}
