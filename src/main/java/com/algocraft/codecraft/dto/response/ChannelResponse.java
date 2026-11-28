package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.Channel;
import java.time.Instant;
import java.util.UUID;

public record ChannelResponse(
    UUID id,
    String name,
    String channelUrl,
    String youtubeChannelId,
    String description,
    String defaultLanguage,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  public static ChannelResponse from(Channel c) {
    return new ChannelResponse(
        c.getId(),
        c.getName(),
        c.getChannelUrl(),
        c.getYoutubeChannelId(),
        c.getDescription(),
        c.getDefaultLanguage(),
        c.getVersion(),
        c.getCreatedAt(),
        c.getUpdatedAt());
  }
}
