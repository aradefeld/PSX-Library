package com.xbox.xbox.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

@Service
public class PsnService {

    private static final String PSN_NODE_BASE_URL = "http://localhost:8081";

    private final WebClient psnWebClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PsnService() {
        this.psnWebClient = WebClient.builder()
                .baseUrl(PSN_NODE_BASE_URL)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    /**
     * Exchanges the PSN auth code OR NPSSO for an access/refresh token pair.
     * Returns the full authorization JSON string to be stored in the user's psnAuthPayload.
     */
    public Mono<String> exchangeAuthCodeOrNpsso(String accessCode, String npsso) {
        Map<String, String> body = new java.util.HashMap<>();
        if (accessCode != null) body.put("accessCode", accessCode);
        if (npsso != null) body.put("npsso", npsso);

        return psnWebClient.post()
                .uri("/api/psn/auth")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .map(responseJson -> {
                    try {
                        JsonNode root = objectMapper.readTree(responseJson);
                        // Return the inner "authorization" object as a string for storage
                        return objectMapper.writeValueAsString(root.path("authorization"));
                    } catch (Exception e) {
                        throw new RuntimeException("Failed to parse PSN auth response", e);
                    }
                });
    }

    public Mono<String> exchangeAuthCode(String accessCode) {
        return exchangeAuthCodeOrNpsso(accessCode, null);
    }

    /**
     * Fetches the PSN game library and profile using a stored authorization payload JSON string.
     * Returns a Mono of the response JSON string containing profile + games.
     */
    public Mono<String> fetchLibrary(String authPayloadJson) {
        try {
            JsonNode authNode = objectMapper.readTree(authPayloadJson);
            Map<String, Object> body = Map.of("authorization", objectMapper.convertValue(authNode, Map.class));

            return psnWebClient.post()
                    .uri("/api/psn/library")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class);
        } catch (Exception e) {
            return Mono.error(new RuntimeException("Failed to build PSN library request: " + e.getMessage()));
        }
    }

    public String extractOnlineId(String libraryJson) {
        try {
            JsonNode root = objectMapper.readTree(libraryJson);
            return root.path("profile").path("onlineId").asText(null);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Fetches trophies for a specific game and player.
     */
    public Mono<String> fetchTrophies(String authPayloadJson, String npCommunicationId) {
        try {
            JsonNode authNode = objectMapper.readTree(authPayloadJson);
            Map<String, Object> body = Map.of(
                "authorization", objectMapper.convertValue(authNode, Map.class),
                "npCommunicationId", npCommunicationId
            );

            return psnWebClient.post()
                    .uri("/api/psn/trophies")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class);
        } catch (Exception e) {
            return Mono.error(new RuntimeException("Failed to request PSN trophies: " + e.getMessage()));
        }
    }

    /**
     * Fetches the trophy summary for all titles in the user's library.
     */
    public Mono<String> fetchTrophySummary(String authPayloadJson) {
        try {
            JsonNode authNode = objectMapper.readTree(authPayloadJson);
            Map<String, Object> body = Map.of("authorization", objectMapper.convertValue(authNode, Map.class));

            return psnWebClient.post()
                    .uri("/api/psn/trophies/summary")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class);
        } catch (Exception e) {
            return Mono.error(new RuntimeException("Failed to request PSN trophy summary: " + e.getMessage()));
        }
    }
}
