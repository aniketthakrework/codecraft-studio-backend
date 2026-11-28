package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.ChannelRequest;
import com.algocraft.codecraft.dto.response.ChannelResponse;
import com.algocraft.codecraft.service.ChannelService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Channels")
@RestController
@RequestMapping("/api/v1/channels")
public class ChannelController {

  private final ChannelService service;

  public ChannelController(ChannelService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<ChannelResponse> create(@Valid @RequestBody ChannelRequest request) {
    ChannelResponse created = service.create(request);
    var location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping
  public List<ChannelResponse> list() {
    return service.list();
  }

  @GetMapping("/{id}")
  public ChannelResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public ChannelResponse update(@PathVariable UUID id, @Valid @RequestBody ChannelRequest request) {
    return service.update(id, request);
  }
}
