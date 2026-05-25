package com.xbox.xbox.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xbox.xbox.model.GameClip;
import com.xbox.xbox.repository.GameClipRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Optional;

@Service
public class ClipService {

    @Autowired
    private GameClipRepository gameClipRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional
    public Mono<Void> syncClips(String xuid, String clipsJson) {
        return Mono.fromRunnable(() -> {
            try {
                JsonNode root = objectMapper.readTree(clipsJson);
                JsonNode gameClips = root.path("gameClips");

                if (gameClips.isArray()) {
                    for (JsonNode clipNode : gameClips) {
                        String clipId = clipNode.path("gameClipId").asText();
                        if (clipId == null || clipId.isEmpty()) continue;

                        Optional<GameClip> existing = gameClipRepository.findByClipId(clipId);
                        GameClip clip = existing.orElse(new GameClip());

                        clip.setClipId(clipId);
                        clip.setXuid(xuid);
                        clip.setTitleId(clipNode.path("titleId").asText());
                        clip.setClipUrl(clipNode.path("gameClipUris").path(0).path("uri").asText());
                        clip.setThumbnailUrl(clipNode.path("thumbnails").path(0).path("uri").asText());
                        clip.setDuration(clipNode.path("durationInSeconds").asInt());

                        String dateStr = clipNode.path("dateRecorded").asText();
                        if (dateStr != null && !dateStr.isEmpty()) {
                            try {
                                clip.setRecordedAt(OffsetDateTime.parse(dateStr).toLocalDateTime());
                            } catch (Exception e) {
                                clip.setRecordedAt(LocalDateTime.now());
                            }
                        }

                        gameClipRepository.save(clip);
                    }
                }
            } catch (Exception e) {
                System.err.println("Error syncing clips: " + e.getMessage());
            }
        }).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()).then();
    }

    public Mono<java.util.List<GameClip>> getStoredClips(String xuid) {
        return Mono.fromCallable(() -> gameClipRepository.findByXuid(xuid))
                .subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic());
    }
}
