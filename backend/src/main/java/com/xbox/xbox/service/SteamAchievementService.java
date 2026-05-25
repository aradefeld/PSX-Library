package com.xbox.xbox.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Service
public class SteamAchievementService {

    private final SteamService steamService;
    private final ObjectMapper objectMapper;

    public SteamAchievementService(SteamService steamService, ObjectMapper objectMapper) {
        this.steamService = steamService;
        this.objectMapper = objectMapper;
    }

    /**
     * Fetches and merges Steam achievements into the unified format.
     */
    public Mono<String> getSteamAchievements(String steamId, String appId) {
        return Mono.zip(
                steamService.getPlayerAchievements(steamId, appId)
                        .onErrorResume(e -> Mono.just("{\"playerstats\":{\"achievements\":[]}}")),
                steamService.getGameSchema(appId)
                        .onErrorResume(e -> Mono.just("{\"game\":{\"availableGameStats\":{\"achievements\":[]}}}"))
        ).map(tuple -> {
            try {
                String progressJson = tuple.getT1();
                String schemaJson = tuple.getT2();

                JsonNode progressRoot = objectMapper.readTree(progressJson);
                JsonNode schemaRoot = objectMapper.readTree(schemaJson);

                JsonNode playerAchievements = progressRoot.path("playerstats").path("achievements");
                JsonNode schemaAchievements = schemaRoot.path("game").path("availableGameStats").path("achievements");

                // Map of apiname -> metadata
                Map<String, JsonNode> metadataMap = new HashMap<>();
                if (schemaAchievements.isArray()) {
                    for (JsonNode sa : schemaAchievements) {
                        metadataMap.put(sa.path("name").asText(), sa);
                    }
                }

                ObjectNode result = objectMapper.createObjectNode();
                ArrayNode achievementsArray = result.putArray("achievements");

                if (playerAchievements.isArray()) {
                    for (JsonNode pa : playerAchievements) {
                        String apiName = pa.path("apiname").asText();
                        JsonNode metadata = metadataMap.get(apiName);

                        ObjectNode achievement = achievementsArray.addObject();
                        achievement.put("id", apiName);
                        achievement.put("name", metadata != null ? metadata.path("displayName").asText(apiName) : apiName);
                        achievement.put("description", metadata != null ? metadata.path("description").asText("") : "");
                        achievement.put("unlocked", pa.path("achieved").asInt() == 1);
                        
                        // Use high-res icon if unlocked, otherwise maybe gray? Steam sends 'icon' and 'icongray'
                        String iconUrl = (metadata != null) 
                            ? (pa.path("achieved").asInt() == 1 ? metadata.path("icon").asText("") : metadata.path("icongray").asText(""))
                            : "";
                        achievement.put("iconUrl", iconUrl);
                    }
                }

                return objectMapper.writeValueAsString(result);
            } catch (Exception e) {
                System.err.println("Error merging Steam achievements: " + e.getMessage());
                return "{\"achievements\":[]}";
            }
        });
    }
}
