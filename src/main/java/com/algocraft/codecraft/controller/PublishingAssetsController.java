package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.ThumbnailRequest;
import com.algocraft.codecraft.dto.request.UpdateMusicRequest;
import com.algocraft.codecraft.dto.response.MusicResponse;
import com.algocraft.codecraft.dto.response.ThumbnailResponse;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.service.MusicService;
import com.algocraft.codecraft.service.ThumbnailService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Background music and the thumbnail of a project. */
@Tag(name = "Music and thumbnail")
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class PublishingAssetsController {

  private final MusicService music;
  private final ThumbnailService thumbnails;

  public PublishingAssetsController(MusicService music, ThumbnailService thumbnails) {
    this.music = music;
    this.thumbnails = thumbnails;
  }

  @GetMapping("/music")
  public MusicResponse getMusic(@PathVariable UUID projectId) {
    return music.get(projectId).orElseThrow(() -> new ResourceNotFoundException("Music of project", projectId));
  }

  /** Uploads (or replaces) the background track: mp3, m4a, aac, wav, ogg or flac, up to 50 MB. */
  @PostMapping(value = "/music", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<MusicResponse> uploadMusic(
      @PathVariable UUID projectId,
      @RequestPart("file") MultipartFile file,
      @RequestParam(required = false) String license,
      @RequestParam(required = false) Double volume) {
    return ResponseEntity.status(201).body(music.upload(projectId, file, license, volume));
  }

  @PatchMapping("/music")
  public MusicResponse updateMusic(
      @PathVariable UUID projectId, @Valid @RequestBody UpdateMusicRequest request) {
    return music.update(projectId, request);
  }

  @DeleteMapping("/music")
  public ResponseEntity<Void> deleteMusic(@PathVariable UUID projectId) {
    music.delete(projectId);
    return ResponseEntity.noContent().build();
  }

  /** The current thumbnail (if any) and the frames it can feature. */
  @GetMapping("/thumbnail")
  public ThumbnailResponse getThumbnail(@PathVariable UUID projectId) {
    return thumbnails.get(projectId);
  }

  /** Draws the thumbnail from a headline and a scene frame. */
  @PostMapping("/thumbnail")
  public ThumbnailResponse createThumbnail(
      @PathVariable UUID projectId, @Valid @RequestBody ThumbnailRequest request) {
    return thumbnails.create(projectId, request);
  }
}
