package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.service.AssetService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Generated media files. Range requests are supported, so audio players can seek. */
@Tag(name = "Assets")
@RestController
@RequestMapping("/api/v1/assets")
public class AssetController {

  private final AssetService service;

  public AssetController(AssetService service) {
    this.service = service;
  }

  @GetMapping("/{id}/content")
  public ResponseEntity<Resource> content(@PathVariable UUID id) {
    var file = service.content(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.mimeType()))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename(file.fileName()).build().toString())
        // File names change on every regeneration, so a file never changes behind its URL.
        .cacheControl(CacheControl.noCache())
        .body(new FileSystemResource(file.path()));
  }

  /** Subtitles converted to WebVTT for the browser's video player. */
  @GetMapping(value = "/{id}/subtitles.vtt", produces = "text/vtt;charset=UTF-8")
  public ResponseEntity<String> webVtt(@PathVariable UUID id) {
    return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(service.webVtt(id));
  }
}
