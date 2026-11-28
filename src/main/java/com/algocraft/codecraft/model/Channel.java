package com.algocraft.codecraft.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "channels")
public class Channel extends BaseEntity {

  @Column(nullable = false, length = 150)
  private String name;

  @Column(name = "channel_url", length = 500)
  private String channelUrl;

  @Column(name = "youtube_channel_id", length = 100)
  private String youtubeChannelId;

  @Column(columnDefinition = "text")
  private String description;

  @Column(name = "default_language", nullable = false, length = 10)
  private String defaultLanguage;

  protected Channel() {}

  public Channel(
      String name,
      String channelUrl,
      String youtubeChannelId,
      String description,
      String defaultLanguage) {
    update(name, channelUrl, youtubeChannelId, description, defaultLanguage);
  }

  public final void update(
      String name,
      String channelUrl,
      String youtubeChannelId,
      String description,
      String defaultLanguage) {
    this.name = name;
    this.channelUrl = channelUrl;
    this.youtubeChannelId = youtubeChannelId;
    this.description = description;
    this.defaultLanguage = defaultLanguage;
  }

  public String getName() {
    return name;
  }

  public String getChannelUrl() {
    return channelUrl;
  }

  public String getYoutubeChannelId() {
    return youtubeChannelId;
  }

  public String getDescription() {
    return description;
  }

  public String getDefaultLanguage() {
    return defaultLanguage;
  }
}
