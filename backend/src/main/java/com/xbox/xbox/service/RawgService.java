package com.xbox.xbox.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class RawgService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${rawg.api.key}")
    private String apiKey;

    public RawgService(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder.baseUrl("https://api.rawg.io/api").build();
        this.objectMapper = objectMapper;
    }

    public static class RawgMetadata {
        public String genres = "";
        public String developers = "";
        public String publishers = "";
        public String released = "";
        public Integer metacritic = null;
    }

    /**
     * Searches for a game by name and returns its full metadata.
     */
    public Mono<RawgMetadata> getMetadataForGame(String gameName, String steamAppId) {
        if (gameName == null || gameName.isBlank()) {
            return Mono.just(new RawgMetadata());
        }

        // Search for the game
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/games")
                        .queryParam("key", apiKey)
                        .queryParam("search", gameName)
                        .queryParam("page_size", 1)
                        .build())
                .retrieve()
                .bodyToMono(String.class)
                .flatMap(searchJson -> {
                    try {
                        JsonNode root = objectMapper.readTree(searchJson);
                        JsonNode results = root.path("results");
                        if (results.isArray() && results.size() > 0) {
                            JsonNode firstResult = results.get(0);
                            String slug = firstResult.path("slug").asText();
                            String resultName = firstResult.path("name").asText();
                            
                            if (isMatchVerified(gameName, resultName)) {
                                System.out.println("RAWG Search for '" + gameName + "' found: " + resultName + " (slug: " + slug + ")");
                                return fetchGameDetails(slug);
                            } else {
                                System.out.println("RAWG Search for '" + gameName + "' returned unrelated result: " + resultName + ". Skipping.");
                            }
                        } else {
                            System.out.println("RAWG Search for '" + gameName + "' returned no results.");
                        }
                    } catch (Exception e) {
                        System.err.println("Search parse failed for '" + gameName + "': " + e.getMessage());
                    }
                    return Mono.just(new RawgMetadata());
                })
                .onErrorResume(e -> {
                    System.err.println("Error fetching metadata from RAWG for '" + gameName + "': " + e.getMessage());
                    return Mono.just(new RawgMetadata());
                });
    }

    private Mono<RawgMetadata> fetchGameDetails(String slug) {
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/games/" + slug)
                        .queryParam("key", apiKey)
                        .build())
                .retrieve()
                .bodyToMono(String.class)
                .map(this::parseMetadataFromJson);
    }

    private RawgMetadata parseMetadataFromJson(String json) {
        RawgMetadata metadata = new RawgMetadata();
        try {
            JsonNode root = objectMapper.readTree(json);
            
            // Genres
            List<String> genres = new ArrayList<>();
            JsonNode genresNode = root.path("genres");
            if (genresNode.isArray()) {
                for (JsonNode genre : genresNode) {
                    genres.add(genre.path("name").asText());
                }
            }
            metadata.genres = genres.stream().collect(Collectors.joining(","));

            // Released
            metadata.released = root.path("released").asText("");
            
            // Metacritic logic
            int bestMetacritic = -1;
            if (root.has("metacritic") && !root.path("metacritic").isNull()) {
                bestMetacritic = root.path("metacritic").asInt();
            }

            JsonNode platformsNode = root.path("metacritic_platforms");
            if (platformsNode.isArray()) {
                for (JsonNode platform : platformsNode) {
                    int score = platform.path("metascore").asInt(-1);
                    if (score > bestMetacritic) {
                        bestMetacritic = score;
                    }
                }
            }

            if (bestMetacritic > 0) {
                metadata.metacritic = bestMetacritic;
            }

            // Developers & Publishers
            metadata.developers = parseNestedNames(root.path("developers"));
            metadata.publishers = parseNestedNames(root.path("publishers"));
            
        } catch (Exception e) {
            System.err.println("Failed to parse RAWG JSON: " + e.getMessage());
        }
        return metadata;
    }

    private String parseNestedNames(JsonNode node) {
        if (!node.isArray()) return "";
        List<String> names = new ArrayList<>();
        for (JsonNode n : node) {
            names.add(n.path("name").asText());
        }
        return names.stream().collect(Collectors.joining(","));
    }

    /**
     * Legacy method for backwards compatibility
     */
    public Mono<String> getGenresForGame(String gameName) {
        return getMetadataForGame(gameName, null).map(m -> m.genres);
    }

    private boolean isMatchVerified(String query, String result) {
        if (query == null || result == null) return false;
        String q = query.toLowerCase().replaceAll("[^a-z0-9 ]", " ").trim();
        String r = result.toLowerCase().replaceAll("[^a-z0-9 ]", " ").trim();
        
        // Exact match (ignoring case/symbols)
        if (q.equals(r)) return true;
        
        String[] queryWords = q.split("\\s+");
        String[] resultWords = r.split("\\s+");
        
        // Check for numbers or roman numerals in query that MUST be in result
        // e.g. "Diablo IV" should not match "Diablo"
        for (String qw : queryWords) {
            if (qw.matches("^[0-9ivxlcdm]+$") && qw.length() > 0) {
                // If it's a number or roman numeral, it must be present in the result
                boolean found = false;
                for (String rw : resultWords) {
                    if (rw.equals(qw)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    // Specific check for "4" vs "iv"?
                    if (qw.equals("iv") && r.contains(" 4")) found = true;
                    else if (qw.equals("4") && r.contains(" iv")) found = true;
                    
                    if (!found) {
                        if (qw.length() > 1 || qw.matches("\\d+")) return false;
                    }
                }
            }
        }
        
        // At least one significant word must match
        for (String qw : queryWords) {
            if (qw.length() < 3) continue;
            for (String rw : resultWords) {
                if (rw.equals(qw)) return true;
            }
        }
        return false;
    }
}
