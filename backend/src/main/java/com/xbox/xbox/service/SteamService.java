package com.xbox.xbox.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;


@Service
public class SteamService {

    private final WebClient steamApiWebClient;
    private final WebClient steamOpenIdWebClient;

    @Value("${steam.api-key}")
    private String steamApiKey;

    public SteamService() {
        this.steamApiWebClient = WebClient.builder()
                .baseUrl("https://api.steampowered.com")
                .build();
        this.steamOpenIdWebClient = WebClient.builder()
                .baseUrl("https://steamcommunity.com/openid/login")
                .build();
    }

    /**
     * Resolves a Steam vanity URL (custom profile name) to a 64-bit Steam ID.
     */
    public Mono<String> resolveVanityURL(String vanityUrl) {
        return steamApiWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/ISteamUser/ResolveVanityURL/v1/")
                        .queryParam("key", steamApiKey)
                        .queryParam("vanityurl", vanityUrl)
                        .build())
                .retrieve()
                .bodyToMono(String.class);
    }

    /**
     * Verifies a Steam OpenID assertion by re-posting to Steam with mode=check_authentication.
     */
    public Mono<Boolean> verifyOpenID(Map<String, String> params) {
        String body = params.entrySet().stream()
        .map(e -> {
            String value = e.getKey().equals("openid.mode") ? "check_authentication" : e.getValue();
            return e.getKey() + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
        })
        .collect(Collectors.joining("&"));

        return steamOpenIdWebClient.post()
        .header("Content-Type", "application/x-www-form-urlencoded")
        .bodyValue(body)
        .retrieve()
        .bodyToMono(String.class)
        .map(response -> response.contains("is_valid:true"))
        .onErrorReturn(false);
    }

    /**
     * Fetches the user's owned games from the Steam API.
     */
    public Mono<String> getOwnedGames(String steamId) {
        return steamApiWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/IPlayerService/GetOwnedGames/v1/")
                        .queryParam("key", steamApiKey)
                        .queryParam("steamid", steamId)
                        .queryParam("include_appinfo", "true")
                        .queryParam("include_played_free_games", "true")
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .bodyToMono(String.class);
    }

    /**
     * Fetches the user's progress for a specific game's achievements.
     */
    public Mono<String> getPlayerAchievements(String steamId, String appId) {
        return steamApiWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/ISteamUserStats/GetPlayerAchievements/v1/")
                        .queryParam("key", steamApiKey)
                        .queryParam("steamid", steamId)
                        .queryParam("appid", appId)
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .bodyToMono(String.class);
    }

    /**
     * Fetches the official names and icons for a game's achievements.
     */
    public Mono<String> getGameSchema(String appId) {
        return steamApiWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/ISteamUserStats/GetSchemaForGame/v2/")
                        .queryParam("key", steamApiKey)
                        .queryParam("appid", appId)
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .bodyToMono(String.class);
    }

    /**
     * Fetches the user's friend list from Steam.
     */
    public Mono<String> getFriendList(String steamId) {
        return steamApiWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/ISteamUser/GetFriendList/v1/")
                        .queryParam("key", steamApiKey)
                        .queryParam("steamid", steamId)
                        .queryParam("relationship", "friend")
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .bodyToMono(String.class);
    }

    /**
     * Fetches the details (name, avatar, status) for a list of Steam IDs.
     */
    public Mono<String> getPlayerSummaries(String steamIds) {
        return steamApiWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/ISteamUser/GetPlayerSummaries/v2/")
                        .queryParam("key", steamApiKey)
                        .queryParam("steamids", steamIds)
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .bodyToMono(String.class);
    }
}
