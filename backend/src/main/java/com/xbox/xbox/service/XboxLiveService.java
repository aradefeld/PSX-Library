package com.xbox.xbox.service;

import com.xbox.xbox.model.MicrosoftTokenResponse;
import com.xbox.xbox.model.XboxAuthRequest;
import com.xbox.xbox.model.XboxAuthResponse;
import com.xbox.xbox.model.XstsAuthRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import com.xbox.xbox.model.CachedXboxData;
import com.xbox.xbox.repository.CachedXboxDataRepository;
import java.time.OffsetDateTime;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.xbox.xbox.util.XboxLiveTitleIdUtil;

@Service
public class XboxLiveService {

    private final WebClient userAuthWebClient;
    private final WebClient xstsAuthWebClient;
    private final WebClient userStatsWebClient;
    private final CachedXboxDataRepository cachedXboxDataRepository;

    @Value("${xbox.client-id}")
    private String clientId;

    @Value("${xbox.client-secret}")
    private String clientSecret;

    @Value("${xbox.authorization-uri}")
    private String authorizationUri;

    @Value("${xbox.token-uri}")
    private String tokenUri;

    @Value("${xbox.redirect-uri}")
    private String redirectUri;

    @Value("${xbox.scope}")
    private String scope;

    @Value("${xbox.api-base-url}")
    private String apiBaseUrl;

    @Value("${xbox.xsts-url}")
    private String xstsUrl;

    @Value("${xbox.sandbox-id}")
    private String sandboxId;

    public XboxLiveService(@Value("${xbox.api-base-url}") String apiBaseUrl,
            @Value("${xbox.xsts-url}") String xstsUrl,
            CachedXboxDataRepository cachedXboxDataRepository) {
        this.userAuthWebClient = WebClient.builder().baseUrl(apiBaseUrl).build();
        this.xstsAuthWebClient = WebClient.builder().baseUrl(xstsUrl).build();
        this.userStatsWebClient = WebClient.builder().baseUrl("https://userstats.xboxlive.com").build();
        this.cachedXboxDataRepository = cachedXboxDataRepository;
    }

    public Mono<MicrosoftTokenResponse> exchangeCodeForTokens(String code) {

        String requestBody = "client_id=" + clientId +
                "&client_secret=" + clientSecret +
                "&code=" + code +
                "&grant_type=authorization_code" +
                "&redirect_uri=" + redirectUri +
                "&scope=" + scope;

        return WebClient.builder()
                .build()
                .post()
                .uri(tokenUri)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(MicrosoftTokenResponse.class)
                .onErrorResume(org.springframework.web.reactive.function.client.WebClientResponseException.class, e -> {
                    System.err.println("Error during Microsoft token exchange: " + e.getResponseBodyAsString());
                    return Mono.error(new RuntimeException("Failed to exchange tokens", e));
                });
    }

    public Mono<XboxAuthResponse> authenticateXBL(String microsoftAccessToken) {
        XboxAuthRequest.Properties properties = new XboxAuthRequest.Properties();
        properties.setAuthMethod("RPS");
        properties.setSiteName("user.auth.xboxlive.com");
        properties.setRpsTicket("d=" + microsoftAccessToken);

        XboxAuthRequest request = new XboxAuthRequest();
        request.setProperties(properties);
        request.setRelyingParty("http://auth.xboxlive.com");
        request.setTokenType("JWT");

        return userAuthWebClient.post()
                .uri("/user/authenticate")
                .header("Content-Type", "application/json")
                .header("x-xbl-contract-version", "1")
                .header("Accept", "application/json")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(XboxAuthResponse.class);
    }

    public Mono<XboxAuthResponse> authorizeXSTS(String xblToken) {
        XstsAuthRequest.XstsProperties properties = new XstsAuthRequest.XstsProperties();
        properties.setSandboxId(sandboxId);
        properties.setUserTokens(new String[] { xblToken });

        XstsAuthRequest request = new XstsAuthRequest();
        request.setProperties(properties);
        request.setRelyingParty("http://xboxlive.com");
        request.setTokenType("JWT");

        Map<String, List<Map<String, String>>> displayClaims = new HashMap<>();
        displayClaims.put("xui", new ArrayList<>());
        request.setDisplayClaims(displayClaims);

        return xstsAuthWebClient.post()
                .uri("/xsts/authorize")
                .header("Content-Type", "application/json")
                .header("x-xbl-contract-version", "1")
                .header("Accept", "application/json")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(XboxAuthResponse.class);
    }

    public Mono<String> getUserProfile(String xuid, String uhs, String xstsToken) {
        return WebClient.builder()
                .baseUrl("https://profile.xboxlive.com")
                .build()
                .get()
                .uri("/users/xuid({xuid})/settings?settings=GameDisplayName,GameDisplayPicRaw,Gamerscore,Gamertag",
                        xuid)
                .header("Authorization", "XBL3.0 x=" + uhs + ";" + xstsToken)
                .header("x-xbl-contract-version", "2")
                .header("Accept", "application/json")
                .retrieve()
                .bodyToMono(String.class);
    }

    public Mono<String> getUserFriends(String xuid, String uhs, String xstsToken) {
        String cacheId = xuid + "_FRIENDS";
        return Mono.fromCallable(() -> cachedXboxDataRepository.findById(cacheId))
                .flatMap(cacheOpt -> {
                    if (cacheOpt.isPresent()) {
                        CachedXboxData cache = cacheOpt.get();
                        boolean stale = cache.getUpdatedAt().isBefore(OffsetDateTime.now().minusMinutes(30));
                        if (stale) {
                            fetchFriendsFromApiAndCache(xuid, uhs, xstsToken, cacheId)
                                    .subscribeOn(Schedulers.boundedElastic())
                                    .subscribe(r -> {}, e -> System.err.println("Background Xbox friends refresh error: " + e.getMessage()));
                        }
                        return Mono.just(cache.getJsonData());
                    }
                    return fetchFriendsFromApiAndCache(xuid, uhs, xstsToken, cacheId);
                });
    }

    private Mono<String> fetchFriendsFromApiAndCache(String xuid, String uhs, String xstsToken, String cacheId) {
        return WebClient.builder()
                .baseUrl("https://peoplehub.xboxlive.com")
                .build()
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/users/xuid({xuid})/people/social/decoration/detail,preferredColor,presenceDetail,multiplayerSummary")
                        .build(xuid))
                .header("Authorization", "XBL3.0 x=" + uhs + ";" + xstsToken)
                .header("x-xbl-contract-version", "5")
                .header("Accept", "application/json")
                .header("Accept-Language", "en-US")
                .retrieve()
                .bodyToMono(String.class)
                .map(json -> {
                    CachedXboxData cache = new CachedXboxData();
                    cache.setId(cacheId);
                    cache.setXuid(xuid);
                    cache.setDataType("FRIENDS");
                    cache.setJsonData(json);
                    cache.setUpdatedAt(OffsetDateTime.now());
                    cachedXboxDataRepository.save(cache);
                    return json;
                })
                .onErrorResume(e -> {
                    System.err.println("Error fetching user friends: " + e.getMessage());
                    return Mono.just("{\"error\": \"Failed to fetch friends data\"}");
                });
    }

    public Mono<String> getUserTitleHistory(String xuid, String uhs, String xstsToken) {
        return WebClient.builder()
                .baseUrl("https://titlehub.xboxlive.com")
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(1 * 1024 * 1024))
                .build()
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/users/xuid({xuid})/titles/titlehistory/decoration/image,scid,detail,stats,achievement")
                        .build(xuid))
                .header("Authorization", "XBL3.0 x=" + uhs + ";" + xstsToken)
                .header("x-xbl-contract-version", "2")
                .header("Accept", "application/json")
                .header("Accept-Language", "en-US")
                .retrieve()
                .bodyToMono(String.class)
                .flatMap(titleHubJson -> {
                    try {
                        ObjectMapper mapper = new ObjectMapper();
                        JsonNode root = mapper.readTree(titleHubJson);
                        JsonNode titles = root.path("titles");
                        if (titles.isMissingNode() || !titles.isArray()) {
                            return Mono.just(titleHubJson);
                        }

                        List<String> scids = new ArrayList<>();
                        for (JsonNode title : titles) {
                            String scid = title.path("serviceConfigId").asText();
                            // Minimal stats check
                            if (scid != null && !scid.isEmpty()) {
                                scids.add(scid);
                            }
                        }
                        if (scids.isEmpty()) {
                            return Mono.just(titleHubJson);
                        }

                        return Flux.fromIterable(scids)
                                .flatMap(scid -> getUserStatsSingle(xuid, uhs, xstsToken, scid))
                                .collectList()
                                .map(statsList -> {
                                    String mergedData = titleHubJson;
                                    for (String statsJson : statsList) {
                                        if (statsJson != null && !statsJson.isEmpty()) {
                                            mergedData = mergeStatsIntoTitles(mergedData, statsJson);
                                        }
                                    }
                                    return mergedData;
                                }).onErrorResume(e -> {
                                    System.err.println("Failed to fetch Userstats: " + e.getMessage());
                                    return Mono.just(titleHubJson);
                                });
                    } catch (Exception e) {
                        System.err.println("Error parsing Titlehub JSON: " + e.getMessage());
                        return Mono.just(titleHubJson);
                    }
                });
    }

    private Mono<String> getUserStatsSingle(String xuid, String uhs, String xstsToken, String scid) {
        // Updated to use the RESTful path format:
        // /users/xuid({xuid})/scids/{scid}/stats/{statName}
        // Also trying contract-version 3 for modern titles
        String url = "/users/xuid(" + xuid + ")/scids/" + scid + "/stats/MinutesPlayed";
        return userStatsWebClient.get()
                .uri(url)
                .header("Authorization", "XBL3.0 x=" + uhs + ";" + xstsToken)
                .header("x-xbl-contract-version", "3")
                .header("x-xbl-sandbox", "RETAIL")
                .header("Accept", "application/json")
                .exchangeToMono(response -> {
                    HttpStatus status = (HttpStatus) response.statusCode();
                    if (status.isError()) {
                        return Mono.empty();
                    }
                    return response.bodyToMono(String.class);
                })
                .onErrorResume(e -> {
                    System.err.println("Userstats error for SCID " + scid + ": " + e.getMessage());
                    return Mono.empty();
                });
    }

    public Mono<String> getGameDetailsAndAchievements(String xuid, String uhs, String xstsToken, String scid) {
        return getUserTitleHistory(xuid, uhs, xstsToken)
                .flatMap(titleHubJson -> {
                    try {
                        ObjectMapper mapper = new ObjectMapper();
                        ObjectNode result = mapper.createObjectNode();

                        JsonNode root = mapper.readTree(titleHubJson);
                        JsonNode titles = root.path("titles");
                        JsonNode titleNode = null;
                        for (JsonNode t : titles) {
                            if (scid.equals(t.path("serviceConfigId").asText(null))) {
                                titleNode = t;
                                break;
                            }
                        }

                        if (titleNode == null) {
                            return Mono.just(mapper.createObjectNode()
                                    .put("error", "Game not found")
                                    .toString());
                        }

                        String name = titleNode.path("name").asText("Unknown");
                        String imageUrl = extractBoxArtFromTitle(titleNode);
                        JsonNode history = titleNode.path("titleHistory");
                        String minutesStr = history.path("minutesPlayed").asText("0");
                        String lastPlayed = history.path("lastTimePlayed").asText(null);

                        int mins = Integer.parseInt(minutesStr);
                        String playTimeFormatted = mins >= 60
                                ? (mins / 60) + "h " + (mins % 60) + "m"
                                : mins + "m";

                        result.put("title", name);
                        result.put("image", imageUrl != null ? imageUrl : "");
                        result.putObject("stats")
                                .put("minutesPlayed", mins)
                                .put("lastPlayedAt", lastPlayed != null ? lastPlayed : "")
                                .put("playTimeFormatted", playTimeFormatted);

                        String titleId = XboxLiveTitleIdUtil.decimalTitleIdFromTitleHubNode(titleNode);

                        if (titleId != null && !titleId.isEmpty()) {
                            return getAchievements(xuid, uhs, xstsToken, titleId)
                                    .map(achievementsJson -> {
                                        try {
                                            JsonNode achRoot = mapper.readTree(achievementsJson);
                                            result.set("achievements", achRoot.path("achievements"));
                                        } catch (JsonProcessingException e) {
                                            result.putArray("achievements");
                                        }
                                        return result.toString();
                                    });
                        } else {
                            result.putArray("achievements");
                            return Mono.just(result.toString());
                        }
                    } catch (Exception e) {
                        System.err.println("Error building game details: " + e.getMessage());
                        return Mono.error(e);
                    }
                });
    }

    private String extractBoxArtFromTitle(JsonNode title) {
        JsonNode images = title.path("images");
        if (images.isArray()) {
            for (JsonNode img : images) {
                String type = img.path("type").asText("");
                if ("BoxArt".equals(type) || "Poster".equals(type)) {
                    return img.path("url").asText(null);
                }
            }
            if (images.size() > 0 && images.get(0).has("url")) {
                return images.get(0).path("url").asText(null);
            }
        }
        JsonNode displayInfo = title.path("displayInfo");
        if (!displayInfo.isMissingNode() && displayInfo.has("imageIcon")) {
            return displayInfo.path("imageIcon").asText(null);
        }
        return null;
    }

    /**
     * Reads the decimal title id from the user's title hub for a given PFN / serviceConfigId (SCID).
     * This matches what {@link #getGameDetailsAndAchievements} uses and fixes cases where a SCID tail heuristic is wrong.
     */
    public Mono<String> getDecimalTitleIdForServiceConfigId(
            String xuid, String uhs, String xstsToken, String serviceConfigId) {
        if (serviceConfigId == null || serviceConfigId.isBlank()) {
            return Mono.empty();
        }
        return getUserTitleHistory(xuid, uhs, xstsToken)
                .flatMap(json -> {
                    try {
                        ObjectMapper mapper = new ObjectMapper();
                        JsonNode root = mapper.readTree(json);
                        for (JsonNode t : root.path("titles")) {
                            if (serviceConfigId.equals(t.path("serviceConfigId").asText(null))) {
                                String id = XboxLiveTitleIdUtil.decimalTitleIdFromTitleHubNode(t);
                                if (id != null && !id.isBlank()) {
                                    return Mono.just(id);
                                }
                                return Mono.empty();
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("getDecimalTitleIdForServiceConfigId: " + e.getMessage());
                    }
                    return Mono.empty();
                });
    }

    public Mono<String> getAchievements(String xuid, String uhs, String xstsToken, String titleId) {
        if (titleId == null || titleId.isBlank()) {
            return Mono.just("{\"achievements\":[]}");
        }
        // Live contract v2: titleId is comma-delimited *decimal* title ids ??? not SCID UUIDs (sending UUID yields 400).
        if (titleId.length() == 36 && titleId.chars().filter(c -> c == '-').count() == 4) {
            System.err.println(
                    "getAchievements: expected decimal titleId, not a UUID/SCID. Re-sync library to populate xboxAchievementTitleId.");
            return Mono.just("{\"achievements\":[]}");
        }
        return WebClient.builder()
                .baseUrl("https://achievements.xboxlive.com")
                .build()
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/users/xuid({xuid})/achievements")
                        .queryParam("titleId", titleId)
                        .queryParam("maxItems", 50)
                        .build(xuid))
                .header("Authorization", "XBL3.0 x=" + uhs + ";" + xstsToken)
                .header("x-xbl-contract-version", "2")
                .header("Accept", "application/json")
                .retrieve()
                .bodyToMono(String.class)
                .onErrorResume(e -> {
                    System.err.println("Achievements API error: " + e.getMessage());
                    return Mono.just("{\"achievements\":[]}");
                });
    }

    private String mergeStatsIntoTitles(String titleHubJson, String statsJson) {
        if (statsJson == null || statsJson.trim().isEmpty()) {
            return titleHubJson;
        }
        try {
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode root = (ObjectNode) mapper.readTree(titleHubJson);
            JsonNode statsRoot = mapper.readTree(statsJson);

            Map<String, String> scidToMinutes = new HashMap<>();

            // Support both direct root or "responses" array wrapper from chunks
            List<JsonNode> responseNodes = new ArrayList<>();
            if (statsRoot.has("responses") && statsRoot.path("responses").isArray()) {
                for (JsonNode res : statsRoot.path("responses")) {
                    responseNodes.add(res);
                }
            } else {
                responseNodes.add(statsRoot);
            }

            for (JsonNode node : responseNodes) {
                // Handle "groups" (Version 3 Batch)
                JsonNode statGroups = node.path("groups");
                if (statGroups.isArray()) {
                    for (JsonNode group : statGroups) {
                        String scid = group.path("scid").asText();
                        JsonNode statList = group.path("stats");
                        if (statList.isArray()) {
                            for (JsonNode stat : statList) {
                                String statName = stat.path("name").asText();
                                if ("MinutesPlayed".equals(statName)) {
                                    scidToMinutes.put(scid, stat.path("value").asText());
                                }
                            }
                        }
                    }
                }

                // Handle individual SCID GET response or "statlist" (Version 2)
                JsonNode statListRoot = node.path("statlist");
                if (!statListRoot.isMissingNode()) {
                    processStatList(statListRoot, scidToMinutes);
                } else if (node.has("scid") && node.path("scid").isTextual()) {
                    // Direct SCID/stats root
                    processStatGroup(node, scidToMinutes);
                }

                // Handle legacy wrapper if present
                JsonNode statLists = node.path("statlistscollection");
                if (statLists.isArray()) {
                    for (JsonNode group : statLists) {
                        processStatList(group, scidToMinutes);
                    }
                }
            }

            ArrayNode titles = (ArrayNode) root.path("titles");
            for (JsonNode titleNode : titles) {
                ObjectNode title = (ObjectNode) titleNode;
                String scid = title.path("serviceConfigId").asText();
                if (scidToMinutes.containsKey(scid)) {
                    String minutes = scidToMinutes.get(scid);
                    ObjectNode history = (ObjectNode) title.path("titleHistory");
                    if (history == null || history.isMissingNode()) {
                        history = title.putObject("titleHistory");
                    }
                    history.put("minutesPlayed", minutes);
                }
            }

            return mapper.writeValueAsString(root);
        } catch (Exception e) {
            System.err.println("Error merging stats: " + e.getMessage());
            return titleHubJson;
        }
    }

    private void processStatList(JsonNode statList, Map<String, String> scidToMinutes) {
        if (statList.isArray()) {
            for (JsonNode group : statList) {
                processStatGroup(group, scidToMinutes);
            }
        } else {
            processStatGroup(statList, scidToMinutes);
        }
    }

    private void processStatGroup(JsonNode group, Map<String, String> scidToMinutes) {
        String groupScid = group.path("scid").asText();
        JsonNode stats = group.path("stats");
        if (stats.isArray()) {
            for (JsonNode stat : stats) {
                String name = stat.path("name").asText();
                if ("MinutesPlayed".equals(name)) {
                    // Use SCID from stat object if parent group doesn't have it
                    String scid = stat.path("scid").isMissingNode() ? groupScid : stat.path("scid").asText();
                    String value = stat.path("value").asText();
                    if (scid != null && !scid.isEmpty() && value != null && !value.isEmpty()) {
                        scidToMinutes.put(scid, value);
                    }
                }
            }
        }
    }
}