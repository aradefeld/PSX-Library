package com.xbox.xbox.controller;

import com.xbox.xbox.service.SteamService;
import com.xbox.xbox.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;
import com.xbox.xbox.repository.CachedXboxDataRepository;

import java.net.URI;
import java.util.Collections;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/steam")
public class SteamAuthController {

    private final SteamService steamService;
    private final UserService userService;
    private final CachedXboxDataRepository cachedXboxDataRepository;
    
    @Value("${steam.redirect-uri}")
    private String steamRedirectUri;
    
    public SteamAuthController(SteamService steamService, UserService userService,
                               CachedXboxDataRepository cachedXboxDataRepository) {
        this.steamService = steamService;
        this.userService = userService;
        this.cachedXboxDataRepository = cachedXboxDataRepository;
    }

    /**
     * Links a Steam ID to a user's account in the database.
     */
    @PostMapping("/link")
    public ResponseEntity<Map<String, String>> linkSteam(@RequestBody Map<String, String> body) {
        String xuid = body.get("xuid");
        String steamId = body.get("steamId");

        if (xuid == null || steamId == null) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "Missing xuid or steamId"));
        }

        try {
            userService.linkProfilesBidirectional(xuid, steamId);
            cachedXboxDataRepository.findById(xuid + "_LIBRARY_UNIFIED")
        .ifPresent(cachedXboxDataRepository::delete);
            return ResponseEntity.ok(Collections.singletonMap("message", "Steam ID linked successfully"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Collections.singletonMap("error", "Failed to link Steam ID: " + e.getMessage()));
        }
    }

    /**
     * Initiates the Steam OpenID login flow by redirecting the user to Steam.
     */
    @GetMapping("/login")
    public ResponseEntity<Void> login() {
        String steamLoginUrl = UriComponentsBuilder.fromUriString("https://steamcommunity.com/openid/login")
                .queryParam("openid.ns", "http://specs.openid.net/auth/2.0")
                .queryParam("openid.mode", "checkid_setup")
                .queryParam("openid.return_to", steamRedirectUri)
                .queryParam("openid.realm", steamRedirectUri.substring(0, steamRedirectUri.indexOf("/", 8)))
                .queryParam("openid.identity", "http://specs.openid.net/auth/2.0/identifier_select")
                .queryParam("openid.claimed_id", "http://specs.openid.net/auth/2.0/identifier_select")
                .build()
                .toUriString();

        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(steamLoginUrl))
                .build();
    }

    /**
     * Handles the Steam OpenID callback. Verifies the assertion and returns the Steam ID.
     */
    @GetMapping("/callback")
    public Mono<ResponseEntity<Map<String, String>>> callback(@RequestParam Map<String, String> params) {
        return steamService.verifyOpenID(params)
                .map(isValid -> {
                    if (isValid) {
                        String claimedId = params.get("openid.claimed_id");
                        String steamId = extractSteamId(claimedId);
                        if (steamId != null) {
                            return ResponseEntity.ok(Collections.singletonMap("steamId", steamId));
                        }
                    }
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .body(Collections.singletonMap("error", "Invalid Steam login"));
                });
    }

    /**
     * Resolves a Steam vanity URL (custom username) to a 64-bit Steam ID.
     */
    @GetMapping("/resolve/{vanityUrl}")
    public Mono<ResponseEntity<String>> resolveVanityUrl(@PathVariable String vanityUrl) {
        return steamService.resolveVanityURL(vanityUrl)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> Mono.just(
                        ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage())));
    }

    @GetMapping("/profile/{steamId}")
public Mono<ResponseEntity<String>> getSteamProfile(@PathVariable String steamId) {
    return steamService.getPlayerSummaries(steamId)
            .map(ResponseEntity::ok)
            .onErrorResume(e -> Mono.just(
                    ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage())));
}

    private String extractSteamId(String claimedId) {
        if (claimedId == null || claimedId.isEmpty()) return null;
        Pattern pattern = Pattern.compile("https://steamcommunity\\.com/openid/id/(\\d+)");
        Matcher matcher = pattern.matcher(claimedId);
        return matcher.find() ? matcher.group(1) : null;
    }
}
