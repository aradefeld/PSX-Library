package com.xbox.xbox.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

@Service
public class SteamFriendService {

    private final SteamService steamService;
    private final ObjectMapper objectMapper;

    public SteamFriendService(SteamService steamService, ObjectMapper objectMapper) {
        this.steamService = steamService;
        this.objectMapper = objectMapper;
    }

    /**
     * Fetches Steam friends and maps them to the Xbox PeopleHub format.
     */
    public Mono<String> getSteamFriends(String steamId) {
        return steamService.getFriendList(steamId)
                .flatMap(json -> {
                    try {
                        JsonNode root = objectMapper.readTree(json);
                        JsonNode friends = root.path("friendslist").path("friends");
                        
                        if (!friends.isArray() || friends.size() == 0) {
                            return Mono.just("{\"people\": []}");
                        }

                        List<String> steamIds = new ArrayList<>();
                        for (JsonNode f : friends) {
                            steamIds.add(f.path("steamid").asText());
                        }

                        // Batch them if needed, but for now just comma separated
                        String idString = String.join(",", steamIds);
                        return steamService.getPlayerSummaries(idString)
                                .map(this::mapSummariesToXboxFormat);
                    } catch (Exception e) {
                        System.err.println("Error parsing Steam friend list: " + e.getMessage());
                        return Mono.just("{\"people\": []}");
                    }
                })
                .onErrorResume(e -> {
                    System.err.println("Steam Friends API error: " + e.getMessage());
                    return Mono.just("{\"people\": []}");
                });
    }

    private String mapSummariesToXboxFormat(String summaryJson) {
        try {
            JsonNode root = objectMapper.readTree(summaryJson);
            JsonNode players = root.path("response").path("players");
            
            ObjectNode result = objectMapper.createObjectNode();
            ArrayNode peopleArray = result.putArray("people");

            if (players.isArray()) {
                for (JsonNode p : players) {
                    ObjectNode friend = peopleArray.addObject();
                    String pXuid = p.path("steamid").asText();
                    String name = p.path("personaname").asText("Steam Friend");
                    int state = p.path("personastate").asInt(0);
                    String gameName = p.path("gameextrainfo").asText("");

                    friend.put("xuid", pXuid);
                    friend.put("gamertag", name);
                    friend.put("platform", "Steam");
                    friend.put("displayName", name);
                    friend.put("displayPicRaw", p.path("avatarfull").asText(""));
                    
                    // Map presence
                    boolean isOnline = state > 0;
                    friend.put("presenceState", isOnline ? "Online" : "Offline");
                    
                    if (!gameName.isEmpty()) {
                        friend.put("presenceText", "In-Game: " + gameName);
                    } else {
                        friend.put("presenceText", isOnline ? "Online" : "Offline");
                    }
                }
            }
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            System.err.println("Error mapping Steam summaries: " + e.getMessage());
            return "{\"people\": []}";
        }
    }
}
