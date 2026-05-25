package com.xbox.xbox.controller;

import com.xbox.xbox.model.XboxCallbackRequest;
import com.xbox.xbox.service.XboxLiveService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import reactor.core.scheduler.Schedulers;

import com.xbox.xbox.service.UserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xbox.xbox.service.LibraryService;
import com.xbox.xbox.service.SteamAchievementService;
import com.xbox.xbox.service.SteamFriendService;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xbox.xbox.model.CachedXboxData;
import com.xbox.xbox.repository.CachedXboxDataRepository;

import org.springframework.web.bind.annotation.PathVariable;
import java.time.OffsetDateTime;

@RestController
public class XboxAuthController {

    private static final int FRIENDS_CACHE_MINUTES = 30;

    private final XboxLiveService xboxLiveService;
    private final UserService userService;
    private final LibraryService libraryService;
    private final SteamAchievementService steamAchievementService;
    private final SteamFriendService steamFriendService;
    private final CachedXboxDataRepository cachedXboxDataRepository;

    public XboxAuthController(XboxLiveService xboxLiveService, UserService userService, LibraryService libraryService, SteamAchievementService steamAchievementService, SteamFriendService steamFriendService, CachedXboxDataRepository cachedXboxDataRepository) {
        this.xboxLiveService = xboxLiveService;
        this.userService = userService;
        this.libraryService = libraryService;
        this.steamAchievementService = steamAchievementService;
        this.steamFriendService = steamFriendService;
        this.cachedXboxDataRepository = cachedXboxDataRepository;
    }

    private String extractGamertagFromProfileJson(String json) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(json);
            JsonNode users = root.path("profileUsers");
            if (users.isArray() && users.size() > 0) {
                JsonNode settings = users.get(0).path("settings");
                if (settings.isArray()) {
                    for (JsonNode setting : settings) {
                        if ("Gamertag".equals(setting.path("id").asText())) {
                            return setting.path("value").asText(null);
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Failed to parse gamertag from profile JSON: " + e.getMessage());
        }
        return null;
    }

    private String extractGamerpicFromProfileJson(String json) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(json);
            JsonNode users = root.path("profileUsers");
            if (users.isArray() && users.size() > 0) {
                JsonNode settings = users.get(0).path("settings");
                if (settings.isArray()) {
                    for (JsonNode setting : settings) {
                        if ("GameDisplayPicRaw".equals(setting.path("id").asText())) {
                            return setting.path("value").asText(null);
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Failed to parse gamerpic from profile JSON: " + e.getMessage());
        }
        return null;
    }

    @PostMapping("/api/xbox/callback")
    public Mono<ResponseEntity<Map<String, String>>> xboxOAuth2Callback(
            @RequestBody XboxCallbackRequest callbackRequest) {
        String code = callbackRequest.getCode();
        String idToken = callbackRequest.getIdToken();

        if (code == null || code.isEmpty()) {
            return Mono.just(ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Collections.singletonMap("error",
                            "Missing 'code' parameter in callback. Ensure Authorization Code Flow is configured correctly.")));
        }

        Mono<String> tokenToUseForXBLAuth;

        if (idToken != null && !idToken.isEmpty()) {
            tokenToUseForXBLAuth = Mono.just(idToken);
        } else {
            tokenToUseForXBLAuth = xboxLiveService.exchangeCodeForTokens(code)
                    .map(microsoftTokenResponse -> microsoftTokenResponse.getAccessToken());
        }

        return tokenToUseForXBLAuth
                .flatMap(token -> xboxLiveService.authenticateXBL(token))
                .flatMap(xblTokenResponse -> xboxLiveService.authorizeXSTS(xblTokenResponse.getToken()))
                .flatMap(authResponse -> {
                    String xstsToken = authResponse.getToken();
                    String uhs = authResponse.getDisplayClaims().getXui()[0].getUhs();
                    String xuid = authResponse.getDisplayClaims().getXui()[0].getXid();

                    return xboxLiveService.getUserProfile(xuid, uhs, xstsToken)
                        .map(profileJson -> {
                            String gamertag = extractGamertagFromProfileJson(profileJson);
                            String gamerpicUrl = extractGamerpicFromProfileJson(profileJson);

                            if (gamertag == null || gamertag.isBlank()) {
                                gamertag = xuid; // fallback
                            }

                            userService.findOrCreateUserByXuid(xuid, gamertag, gamerpicUrl);

                            HttpHeaders headers = new HttpHeaders();
                            headers.setLocation(URI.create(String.format(
                                    "http://localhost:5173/dashboard?xsts_token=%s&xuid=%s&uhs=%s",
                                    xstsToken, xuid, uhs)));

                            return new ResponseEntity<>(
                                    Collections.singletonMap("message", "Authentication successful"),
                                    headers,
                                    HttpStatus.OK);
                        });
                                })
                .onErrorResume(error -> {
                    System.err.println("Error in Xbox OAuth2 flow: " + error.getMessage());
                    return Mono.just(ResponseEntity
                            .status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body(Collections.singletonMap("error", "Xbox OAuth2 flow failed: " + error.getMessage())));
                });
    }

    @GetMapping("/api/user/steam-id")
    public ResponseEntity<Map<String, String>> getLinkedSteamId(
            @RequestHeader("X-XUID") String xuid) {
        String steamId = userService.getSteamIdByXuid(xuid);
        if (steamId != null && !steamId.isEmpty()) {
            return ResponseEntity.ok(Map.of("steamId", steamId));
        }
        return ResponseEntity.ok(Map.of("steamId", ""));
    }

    @GetMapping("/api/xbox/profile")
    public Mono<ResponseEntity<String>> getXboxProfile(
            @RequestHeader("X-XSTS-Token") String xstsToken,
            @RequestHeader("X-XUID") String xuid,
            @RequestHeader("X-UHS") String uhs) {
        return xboxLiveService.getUserProfile(xuid, uhs, xstsToken)
                .map(profileData -> {
                    String gamertag = extractGamertagFromProfileJson(profileData);
                    String gamerpicUrl = extractGamerpicFromProfileJson(profileData);
                    if (gamertag != null) {
                        userService.findOrCreateUserByXuid(xuid, gamertag, gamerpicUrl);
                    }
                    return ResponseEntity.ok(profileData);
                })
                .onErrorResume(error -> {
                    System.err.println("Error fetching Xbox profile: " + error.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body("Failed to fetch profile: " + error.getMessage()));
                });
    }

    @GetMapping("/api/xbox/library")
    public Mono<ResponseEntity<String>> getXboxLibrary(
            @RequestHeader("X-XSTS-Token") String xstsToken,
            @RequestHeader("X-XUID") String xuid,
            @RequestHeader("X-UHS") String uhs) {
        return libraryService.getOrRefreshLibrary(xuid, uhs, xstsToken)
            .map(ResponseEntity::ok)
            .onErrorResume(error -> {
                System.err.println("Error fetching Xbox library: " + error.getMessage());
                return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("Failed to fetch library: " + error.getMessage()));
            });
}

    @GetMapping("/api/xbox/friends")
    public Mono<ResponseEntity<String>> getXboxFriends(
            @RequestHeader("X-XSTS-Token") String xstsToken,
            @RequestHeader("X-XUID") String xuid,
            @RequestHeader("X-UHS") String uhs) {
        String cacheId = xuid + "_FRIENDS_MERGED";
        java.util.Optional<CachedXboxData> cached = cachedXboxDataRepository.findById(cacheId);
        if (cached.isPresent()) {
            CachedXboxData cache = cached.get();
            boolean stale = cache.getUpdatedAt().isBefore(OffsetDateTime.now().minusMinutes(FRIENDS_CACHE_MINUTES));
            if (stale) {
                buildMergedFriends(xuid, uhs, xstsToken, cacheId)
                        .subscribeOn(Schedulers.boundedElastic())
                        .subscribe(r -> {}, e -> System.err.println("Background friends refresh error: " + e.getMessage()));
            }
            return Mono.just(ResponseEntity.ok(cache.getJsonData()));
        }
        return buildMergedFriends(xuid, uhs, xstsToken, cacheId)
                .map(ResponseEntity::ok)
                .onErrorResume(error -> {
                    System.err.println("Error fetching combined friends: " + error.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body("{\"people\":[]}"));
                });
    }

    private Mono<String> buildMergedFriends(String xuid, String uhs, String xstsToken, String cacheId) {
        String steamId = userService.getSteamIdByXuid(xuid);
        Mono<String> xboxFriends = xboxLiveService.getUserFriends(xuid, uhs, xstsToken)
                .onErrorResume(e -> Mono.just("{\"people\":[]}"));
        Mono<String> steamFriends = (steamId != null)
                ? steamFriendService.getSteamFriends(steamId).onErrorResume(e -> Mono.just("{\"people\":[]}"))
                : Mono.just("{\"people\":[]}");

        return Mono.zip(xboxFriends, steamFriends)
                .map(tuple -> mergeFriends(tuple.getT1(), tuple.getT2()))
                .doOnNext(mergedJson -> {
                    CachedXboxData cache = cachedXboxDataRepository.findById(cacheId).orElse(new CachedXboxData());
                    cache.setId(cacheId);
                    cache.setXuid(xuid);
                    cache.setDataType("FRIENDS_MERGED");
                    cache.setJsonData(mergedJson);
                    cache.setUpdatedAt(OffsetDateTime.now());
                    cachedXboxDataRepository.save(cache);
                    Schedulers.boundedElastic().schedule(() -> upsertFriendUsers(mergedJson));
                });
    }

    private String mergeFriends(String xboxJson, String steamJson) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode xboxRoot = (ObjectNode) mapper.readTree(xboxJson);
            JsonNode steamRoot = mapper.readTree(steamJson);
            
            ArrayNode xboxPeople = (ArrayNode) xboxRoot.path("people");
            JsonNode steamPeople = steamRoot.path("people");
            
            if (xboxPeople.isArray()) {
                for (JsonNode p : xboxPeople) {
                    if (p.has("displayPicRaw")) {
                        String clean = libraryService.ensureAbsoluteHttpsUrl(p.get("displayPicRaw").asText());
                        ((ObjectNode) p).put("displayPicRaw", clean);
                    }
                }
            }

            if (steamPeople.isArray()) {
                for (JsonNode p : steamPeople) {
                    xboxPeople.add(p);
                }
            }

            // Sort logic: Online at the top, then alphabetically
            List<JsonNode> sortedList = new ArrayList<>();
            for (JsonNode node : xboxPeople) {
                sortedList.add(node);
            }

            Collections.sort(sortedList, (a, b) -> {
                String stateA = a.path("presenceState").asText("Offline");
                String stateB = b.path("presenceState").asText("Offline");

                if (stateA.equals(stateB)) {
                    String tagA = a.path("gamertag").asText("").toLowerCase();
                    String tagB = b.path("gamertag").asText("").toLowerCase();
                    return tagA.compareTo(tagB);
                }

                if (stateA.equals("Online")) return -1;
                if (stateB.equals("Online")) return 1;

                return stateA.compareTo(stateB);
            });

            xboxPeople.removeAll();
            for (JsonNode node : sortedList) {
                xboxPeople.add(node);
            }

            return mapper.writeValueAsString(xboxRoot);
        } catch (Exception e) {
            System.err.println("Error merging friend lists: " + e.getMessage());
            return xboxJson;
        }
    }

    private void upsertFriendUsers(String mergedJson) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode people = mapper.readTree(mergedJson).path("people");
            if (!people.isArray()) return;
    
            for (JsonNode person : people) {
                String xuid = person.path("xuid").asText("");
                String gamertag = person.path("gamertag").asText("Unknown");
                String gamerpic = person.path("displayPicRaw").asText(null);
                if (xuid.isEmpty()) continue;
    
                // Steam IDs are 17-digit numbers starting with 7
                if (xuid.length() >= 17 && xuid.startsWith("7")) {
                    userService.findOrCreateUserBySteamId(xuid, gamertag, gamerpic);
                } else {
                    userService.findOrCreateUserByXuid(xuid, gamertag, gamerpic);
                }
            }
        } catch (Exception e) {
            System.err.println("Error upserting friend users: " + e.getMessage());
        }
    }

    @GetMapping("/api/xbox/game/{scid}")
    public Mono<ResponseEntity<String>> getGameDetails(
            @PathVariable String scid,
            @RequestParam(required = false) String steamAppId,
            @RequestParam(required = false) String xboxId,
            @RequestHeader("X-XSTS-Token") String xstsToken,
            @RequestHeader("X-XUID") String xuid,
            @RequestHeader("X-UHS") String uhs) {
        
        String actualSteamAppId = steamAppId;
        String actualXboxScid = xboxId;

        // If scid is provided in path, assign it appropriately if the query params are missing
        if (scid.matches("\\d+")) {
            if (actualSteamAppId == null) actualSteamAppId = scid;
        } else {
            if (actualXboxScid == null) actualXboxScid = scid;
        }

        // Case 1: Merged Game (Both Steam and Xbox IDs present)
        if (actualSteamAppId != null && actualXboxScid != null) {
            String steamIdForUser = userService.getSteamIdByXuid(xuid);
            Mono<String> xboxData = xboxLiveService.getGameDetailsAndAchievements(xuid, uhs, xstsToken, actualXboxScid)
                    .onErrorResume(e -> Mono.just("{\"achievements\":[]}"));
            
            String finalSteamAppId = actualSteamAppId;
            Mono<String> steamData = (steamIdForUser != null) 
                    ? steamAchievementService.getSteamAchievements(steamIdForUser, finalSteamAppId)
                    : Mono.just("{\"achievements\":[]}");

            return Mono.zip(xboxData, steamData)
                    .map(tuple -> mergeAchievements(tuple.getT1(), tuple.getT2()))
                    .map(ResponseEntity::ok);
        }

        // Case 2: Pure Steam Game
        if (actualSteamAppId != null) {
            String steamId = userService.getSteamIdByXuid(xuid);
            if (steamId == null || steamId.isEmpty()) {
                return Mono.just(ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body("{\"error\":\"Linked Steam ID not found for this user.\", \"achievements\":[]}"));
            }
            return steamAchievementService.getSteamAchievements(steamId, actualSteamAppId)
                    .map(ResponseEntity::ok)
                    .onErrorResume(error -> Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body("{\"achievements\":[]}")));
        }

        // Case 3: Pure Xbox Game
        return xboxLiveService.getGameDetailsAndAchievements(xuid, uhs, xstsToken, actualXboxScid != null ? actualXboxScid : scid)
                .map(ResponseEntity::ok)
                .onErrorResume(error -> Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("Failed to fetch game details: " + error.getMessage())));
    }

    private String mergeAchievements(String xboxJson, String steamJson) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode xboxRoot = (ObjectNode) mapper.readTree(xboxJson);
            JsonNode steamRoot = mapper.readTree(steamJson);
            
            ArrayNode xboxAchievements = (ArrayNode) xboxRoot.path("achievements");
            JsonNode steamAchievements = steamRoot.path("achievements");

            Map<String, JsonNode> merged = new LinkedHashMap<>();

            if (xboxAchievements.isArray()) {
                for (JsonNode a : xboxAchievements) {
                    String name = a.path("name").asText("").toLowerCase().trim();
                    if (!name.isEmpty()) merged.put(name, a);
                }
            }

            if (steamAchievements.isArray()) {
                for (JsonNode a : steamAchievements) {
                    String name = a.path("name").asText("").toLowerCase().trim();
                    if (name.isEmpty()) continue;

                    if (merged.containsKey(name)) {
                        boolean steamUnlocked = a.path("unlocked").asBoolean(false) || a.path("progressState").asText("").equals("Achieved");
                        if (steamUnlocked) {
                            JsonNode existing = merged.get(name);
                            if (existing instanceof ObjectNode) {
                                ((ObjectNode) existing).put("progressState", "Achieved");
                                ((ObjectNode) existing).put("unlocked", true);
                            }
                        }
                    } else {
                        merged.put(name, a);
                    }
                }
            }

            xboxRoot.set("achievements", mapper.valueToTree(new ArrayList<>(merged.values())));
            return mapper.writeValueAsString(xboxRoot);
        } catch (Exception e) {
            return xboxJson;
        }
    }

    @GetMapping("/api/xbox/library/{targetXuid}")
    public Mono<ResponseEntity<String>> getFriendLibrary(
            @PathVariable String targetXuid,
            @RequestHeader("X-XSTS-Token") String xstsToken,
            @RequestHeader("X-XUID") String xuid,
            @RequestHeader("X-UHS") String uhs) {
        return libraryService.getFriendLibrary(targetXuid, uhs, xstsToken)
                .map(ResponseEntity::ok)
                .onErrorResume(error -> {
                    System.err.println("Error fetching friend library: " + error.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body("Failed to fetch friend library: " + error.getMessage()));
                });
    }

    @GetMapping("/api/xbox/recommendations")
    public Mono<ResponseEntity<String>> getRecommendations(
            @RequestHeader("X-XUID") String xuid,
            @RequestParam(required = false, defaultValue = "") String genre,
            @RequestParam(required = false, defaultValue = "default") String sortBy) {
        return libraryService.getRecommendedGames(xuid, genre, sortBy)
                .map(ResponseEntity::ok)
                .onErrorResume(error -> {
                    System.err.println("Error fetching recommended games: " + error.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body("{\"titles\":[]}"));
                });
    }
}
