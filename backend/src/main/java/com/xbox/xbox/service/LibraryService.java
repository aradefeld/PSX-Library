// backend/src/main/java/com/xbox/xbox/service/LibraryService.java
package com.xbox.xbox.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xbox.xbox.model.Game;
import com.xbox.xbox.model.UserGame;
import com.xbox.xbox.repository.GameRepository;
import com.xbox.xbox.repository.UserGameRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import reactor.core.scheduler.Schedulers;
import com.xbox.xbox.util.XboxLiveTitleIdUtil;
import com.xbox.xbox.model.User;
import com.xbox.xbox.repository.UserRepository;
import com.xbox.xbox.model.CachedXboxData;
import com.xbox.xbox.repository.CachedXboxDataRepository;

import java.util.LinkedHashMap;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@Service
public class LibraryService {

    private static final int CACHE_MINUTES = 30;

    private final UserGameRepository userGameRepository;
    private final GameRepository gameRepository;
    private final XboxLiveService xboxLiveService;
    private final SteamService steamService;
    private final UserRepository userRepository;
    private final CachedXboxDataRepository cachedXboxDataRepository;
    private final RawgService rawgService;
    private final PsnService psnService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LibraryService(UserGameRepository userGameRepository,
                          GameRepository gameRepository,
                          XboxLiveService xboxLiveService,
                          SteamService steamService,
                          UserRepository userRepository,
                          CachedXboxDataRepository cachedXboxDataRepository,
                          RawgService rawgService,
                          PsnService psnService) {
        this.userGameRepository = userGameRepository;
        this.gameRepository = gameRepository;
        this.xboxLiveService = xboxLiveService;
        this.steamService = steamService;
        this.userRepository = userRepository;
        this.cachedXboxDataRepository = cachedXboxDataRepository;
        this.rawgService = rawgService;
        this.psnService = psnService;
    }

    /**
     * Returns library data for the user immediately from cache (stale-while-revalidate).
     * If cache is missing, blocks on first sync. If stale, serves old data and refreshes in background.
     */
    public Mono<String> getOrRefreshLibrary(String xuid, String uhs, String xstsToken) {
        String cacheId = xuid + "_LIBRARY_UNIFIED";

        return Mono.fromCallable(() -> cachedXboxDataRepository.findById(cacheId))
                .flatMap(cacheOpt -> {
                    if (cacheOpt.isPresent()) {
                        CachedXboxData cache = cacheOpt.get();
                        boolean stale = cache.getUpdatedAt().isBefore(OffsetDateTime.now().minusMinutes(CACHE_MINUTES));
                        if (stale) {
                            // Return stale data immediately; refresh happens in background
                            performFullSyncAndRebuildCache(xuid, uhs, xstsToken, cacheId)
                                    .subscribeOn(Schedulers.boundedElastic())
                                    .subscribe(
                                            r -> {},
                                            e -> System.err.println("Background library refresh error: " + e.getMessage())
                                    );
                        }
                        return Mono.just(cache.getJsonData());
                    }
                    // No cache yet — first load, must wait for sync
                    return performFullSyncAndRebuildCache(xuid, uhs, xstsToken, cacheId);
                });
    }

    private Mono<String> performFullSyncAndRebuildCache(String xuid, String uhs, String xstsToken, String cacheId) {
        return Mono.fromCallable(() -> userRepository.findById(xuid))
                .flatMap(userOpt -> {
                    User user = userOpt.orElse(null);
                    String steamId = (user != null) ? user.getSteamId() : null;
                    Mono<Void> xboxSync = fetchFromXboxAndSave(xuid, uhs, xstsToken).then();
                    
                    Mono<Void> steamSync = (steamId != null) 
                        ? steamService.getOwnedGames(steamId)
                            .flatMap(json -> Mono.fromRunnable(() -> syncSteamLibraryFromJson(xuid, json))
                                .subscribeOn(Schedulers.boundedElastic())
                                .then())
                        : Mono.empty();
                    
                    String psnAuthPayload = (user != null) ? user.getPsnAuthPayload() : null;
                    Mono<Void> psnSync = (psnAuthPayload != null)
                        ? psnService.fetchLibrary(psnAuthPayload)
                            .flatMap(json -> Mono.fromRunnable(() -> syncPsnLibraryFromJson(xuid, json))
                                .subscribeOn(Schedulers.boundedElastic())
                                .then())
                            .then(psnService.fetchTrophySummary(psnAuthPayload)
                                .flatMap(json -> Mono.fromRunnable(() -> syncPsnTrophySummaryFromJson(xuid, json))
                                    .subscribeOn(Schedulers.boundedElastic())
                                    .then()))
                        : Mono.empty();

                    return Mono.zip(
                        xboxSync.onErrorResume(e -> {
                            System.err.println("Xbox Sync failed: " + e.getMessage());
                            return Mono.empty();
                        }), 
                        steamSync.onErrorResume(e -> {
                            System.err.println("Steam Sync failed: " + e.getMessage());
                            return Mono.empty();
                        }),
                        psnSync.onErrorResume(e -> {
                            System.err.println("PSN Sync failed: " + e.getMessage());
                            return Mono.empty();
                        })
                    )
                    .then(Mono.fromCallable(() -> {
                        String libraryJson = buildLibraryJsonFromDb(xuid);
                        
                        // Save to cache (update if exists)
                        CachedXboxData cache = cachedXboxDataRepository.findById(cacheId)
                                .orElse(new CachedXboxData());
                        cache.setId(cacheId);
                        cache.setXuid(xuid);
                        cache.setDataType("LIBRARY_UNIFIED");
                        cache.setJsonData(libraryJson);
                        cache.setUpdatedAt(OffsetDateTime.now());
                        cachedXboxDataRepository.save(cache);
                        return libraryJson;
                    }));
                });
    }

    /**
     * Calls Xbox API, parses response, upserts into games and user_games.
     */
    private Mono<String> fetchFromXboxAndSave(String xuid, String uhs, String xstsToken) {
        return xboxLiveService.getUserTitleHistory(xuid, uhs, xstsToken)
                .doOnNext(json -> Mono.fromRunnable(() -> syncLibraryFromJson(xuid, json))
                        .subscribeOn(Schedulers.boundedElastic())
                        .subscribe())
                .map(json -> json);
    }

    /**
     * Decimal title id for achievements.xboxlive.com (see {@link XboxLiveTitleIdUtil} for SCID/heuristics).
     */
    private String extractXboxDecimalTitleIdForAchievements(JsonNode titleNode, String scid) {
        String fromNode = titleNode != null && !titleNode.isMissingNode()
                ? XboxLiveTitleIdUtil.decimalTitleIdFromTitleHubNode(titleNode) : null;
        if (fromNode != null && !fromNode.isEmpty()) {
            return fromNode;
        }
        return XboxLiveTitleIdUtil.decimalTitleIdFromScidHeuristic(scid);
    }

    private void syncLibraryFromJson(String xuid, String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode titles = root.path("titles");
            if (!titles.isArray()) return;

            OffsetDateTime now = OffsetDateTime.now();

            for (JsonNode titleNode : titles) {
                String scid = titleNode.path("serviceConfigId").asText();
                if (scid == null || scid.isEmpty()) continue;

                String name = titleNode.path("name").asText("");
                String boxArtUrl = extractBoxArtUrl(titleNode);

                // 1. Unified Game Lookup (by Xbox ID, Exact Name, or Normalized Name)
                Game game = gameRepository.findByXboxTitleId(scid)
                        .or(() -> gameRepository.findByNameIgnoreCase(name))
                        .or(() -> findGameByNormalizedName(name))
                        .orElseGet(Game::new);

                if (game.getId() == null) {
                    game.setName(name);
                    game.setXboxTitleId(scid);
                } else if (game.getXboxTitleId() == null) {
                    game.setXboxTitleId(scid);
                }
                String achTid = extractXboxDecimalTitleIdForAchievements(titleNode, scid);
                if (achTid != null) {
                    game.setXboxAchievementTitleId(achTid);
                }
                
                if (game.getBoxArtUrl() == null) game.setBoxArtUrl(boxArtUrl);
                game.setUpdatedAt(java.time.LocalDateTime.now());
                Game savedGame = gameRepository.save(game);

                // Metadata fetch (Genres, Developers, Publishers, Metacritic, Release Date)
                if (savedGame.getGenres() == null || savedGame.getDevelopers() == null || savedGame.getMetacritic() == null) {
                    final java.util.UUID savedId = savedGame.getId();
                    rawgService.getMetadataForGame(name, null)
                            .subscribeOn(Schedulers.boundedElastic())
                            .subscribe(meta -> {
                                if (meta != null) {
                                    gameRepository.findById(savedId).ifPresent(g -> {
                                        g.setGenres(meta.genres);
                                        g.setDevelopers(meta.developers);
                                        g.setPublishers(meta.publishers);
                                        g.setReleased(meta.released);
                                        g.setMetacritic(meta.metacritic);
                                        gameRepository.save(g);
                                    });
                                }
                            }, e -> System.err.println("Metadata fetch failed for '" + name + "': " + e.getMessage()));
                }

                // 2. Sum Playtime in UserGame
                Integer minutesPlayed = extractMinutesPlayed(titleNode);
                UserGame userGame = userGameRepository.findByUserIdAndGameId(xuid, savedGame.getId())
                        .orElseGet(() -> {
                            UserGame ug = new UserGame();
                            ug.setUserId(xuid);
                            ug.setGameId(savedGame.getId());
                            ug.setCreatedAt(now);
                            return ug;
                        });
                
                userGame.setXboxMinutes(minutesPlayed);
                // Total = Sum of all platform-specific fields
                int total = (userGame.getXboxMinutes() != null ? userGame.getXboxMinutes() : 0) +
                            (userGame.getSteamMinutes() != null ? userGame.getSteamMinutes() : 0) +
                            (userGame.getPsnMinutes() != null ? userGame.getPsnMinutes() : 0);
                userGame.setMinutesPlayed(total);
                
                OffsetDateTime lastPlayed = extractLastPlayedAt(titleNode);
                if (userGame.getLastPlayedAt() == null || (lastPlayed != null && lastPlayed.isAfter(userGame.getLastPlayedAt()))) {
                    userGame.setLastPlayedAt(lastPlayed);
                }
                
                userGame.setUpdatedAt(now);
                userGameRepository.save(userGame);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to sync library from Xbox JSON", e);
        }
    }

    private void syncSteamLibraryFromJson(String xuid, String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode response = root.path("response");
            JsonNode games = response.path("games");
            
            if (!games.isArray()) return;

            OffsetDateTime now = OffsetDateTime.now();

            for (JsonNode gameNode : games) {
                String appId = gameNode.path("appid").asText();
                if (appId == null || appId.isEmpty()) continue;

                String name = gameNode.path("name").asText("");
                String boxArtUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/" + appId + "/library_600x900.jpg";

                // 1. Unified Game Lookup
                Game game = gameRepository.findBySteamAppId(appId)
                        .or(() -> gameRepository.findByNameIgnoreCase(name))
                        .or(() -> findGameByNormalizedName(name))
                        .orElseGet(Game::new);

                if (game.getId() == null) {
                    game.setName(name);
                    game.setSteamAppId(appId);
                } else if (game.getSteamAppId() == null) {
                    game.setSteamAppId(appId);
                }
                
                if (game.getBoxArtUrl() == null) game.setBoxArtUrl(boxArtUrl);
                game.setUpdatedAt(java.time.LocalDateTime.now());
                Game savedGame = gameRepository.save(game);

                // Metadata fetch (Genres, Developers, Publishers, Metacritic, Release Date)
                if (savedGame.getGenres() == null || savedGame.getDevelopers() == null || savedGame.getMetacritic() == null) {
                    final java.util.UUID savedId = savedGame.getId();
                    rawgService.getMetadataForGame(name, appId)
                            .subscribeOn(Schedulers.boundedElastic())
                            .subscribe(meta -> {
                                if (meta != null) {
                                    gameRepository.findById(savedId).ifPresent(g -> {
                                        g.setGenres(meta.genres);
                                        g.setDevelopers(meta.developers);
                                        g.setPublishers(meta.publishers);
                                        g.setReleased(meta.released);
                                        g.setMetacritic(meta.metacritic);
                                        gameRepository.save(g);
                                    });
                                }
                            }, e -> System.err.println("Metadata fetch failed for '" + name + "': " + e.getMessage()));
                }

                // 2. Sum Playtime in UserGame
                Integer minutesPlayed = gameNode.path("playtime_forever").asInt(0);
                long lastPlayedUnix = gameNode.path("rtime_last_played").asLong(0);

                UserGame userGame = userGameRepository.findByUserIdAndGameId(xuid, savedGame.getId())
                        .orElseGet(() -> {
                            UserGame ug = new UserGame();
                            ug.setUserId(xuid);
                            ug.setGameId(savedGame.getId());
                            ug.setCreatedAt(now);
                            return ug;
                        });
                
                userGame.setSteamMinutes(minutesPlayed);
                int total = (userGame.getXboxMinutes() != null ? userGame.getXboxMinutes() : 0) +
                            (userGame.getSteamMinutes() != null ? userGame.getSteamMinutes() : 0) +
                            (userGame.getPsnMinutes() != null ? userGame.getPsnMinutes() : 0);
                userGame.setMinutesPlayed(total);

                if (lastPlayedUnix > 0) {
                    OffsetDateTime lastPlayed = OffsetDateTime.ofInstant(
                        java.time.Instant.ofEpochSecond(lastPlayedUnix),
                        java.time.ZoneOffset.UTC);
                    if (userGame.getLastPlayedAt() == null || lastPlayed.isAfter(userGame.getLastPlayedAt())) {
                        userGame.setLastPlayedAt(lastPlayed);
                    }
                }

                userGame.setUpdatedAt(now);
                userGameRepository.save(userGame);
            }
        } catch (Exception e) {
            System.err.println("Failed to sync library from Steam JSON: " + e.getMessage());
        }
    }

    public Mono<Void> syncPsnLibrary(String xuid, String json) {
        return Mono.fromRunnable(() -> syncPsnLibraryFromJson(xuid, json))
                .subscribeOn(Schedulers.boundedElastic())
                .then();
    }

    private void syncPsnLibraryFromJson(String xuid, String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            
            if (root.has("refreshedAuth") && !root.get("refreshedAuth").isNull()) {
                String newAuthPayload = objectMapper.writeValueAsString(root.get("refreshedAuth"));
                userRepository.findByXuid(xuid).ifPresent(user -> {
                    user.setPsnAuthPayload(newAuthPayload);
                    userRepository.save(user);
                });
            }

            JsonNode games = root.path("games");
            if (!games.isArray()) return;

            OffsetDateTime now = OffsetDateTime.now();

            for (JsonNode gameNode : games) {
                String npCommId = gameNode.path("npCommunicationId").asText();
                if (npCommId == null || npCommId.isEmpty()) continue;

                String name = gameNode.path("trophyTitleName").asText("");
                String boxArtUrl = gameNode.path("trophyTitleIconUrl").asText(null);

                // 1. Unified Game Lookup
                Game game = gameRepository.findByPsnTitleId(npCommId)
                        .or(() -> gameRepository.findByNameIgnoreCase(name))
                        .or(() -> findGameByNormalizedName(name))
                        .orElseGet(Game::new);

                if (game.getId() == null) {
                    game.setName(name);
                    game.setPsnTitleId(npCommId);
                } else if (game.getPsnTitleId() == null) {
                    game.setPsnTitleId(npCommId);
                }
                
                if (game.getBoxArtUrl() == null) game.setBoxArtUrl(boxArtUrl);
                game.setUpdatedAt(java.time.LocalDateTime.now());
                Game savedGame = gameRepository.save(game);

                // Metadata fetch (Genres, Developers, Publishers, Metacritic, Release Date)
                if (savedGame.getGenres() == null || savedGame.getDevelopers() == null || savedGame.getMetacritic() == null) {
                    final java.util.UUID savedId = savedGame.getId();
                    rawgService.getMetadataForGame(name, null)
                            .subscribeOn(Schedulers.boundedElastic())
                            .subscribe(meta -> {
                                if (meta != null) {
                                    gameRepository.findById(savedId).ifPresent(g -> {
                                        g.setGenres(meta.genres);
                                        g.setDevelopers(meta.developers);
                                        g.setPublishers(meta.publishers);
                                        g.setReleased(meta.released);
                                        g.setMetacritic(meta.metacritic);
                                        gameRepository.save(g);
                                    });
                                }
                            }, e -> System.err.println("Metadata fetch failed for '" + name + "': " + e.getMessage()));
                }

                // 2. Sum Playtime in UserGame
                Integer minutesPlayed = gameNode.path("playDurationMinutes").asInt(1);
                String platform = gameNode.path("platform").asText("PS4");
                String lastPlayedStr = gameNode.path("lastPlayedDateTime").asText(null);
                OffsetDateTime lastPlayed = (lastPlayedStr != null) ? OffsetDateTime.parse(lastPlayedStr) : null;

                UserGame userGame = userGameRepository.findByUserIdAndGameId(xuid, savedGame.getId())
                        .orElseGet(() -> {
                            UserGame ug = new UserGame();
                            ug.setUserId(xuid);
                            ug.setGameId(savedGame.getId());
                            ug.setCreatedAt(now);
                            return ug;
                        });
                
                userGame.setPsnMinutes(minutesPlayed);
                userGame.setPsnPlatform(platform);
                
                int total = (userGame.getXboxMinutes() != null ? userGame.getXboxMinutes() : 0) +
                            (userGame.getSteamMinutes() != null ? userGame.getSteamMinutes() : 0) +
                            (userGame.getPsnMinutes() != null ? userGame.getPsnMinutes() : 0);
                userGame.setMinutesPlayed(total);
                
                if (userGame.getLastPlayedAt() == null || (lastPlayed != null && lastPlayed.isAfter(userGame.getLastPlayedAt()))) {
                    userGame.setLastPlayedAt(lastPlayed);
                }
                
                userGame.setUpdatedAt(now);
                userGameRepository.save(userGame);
            }
        } catch (Exception e) {
            System.err.println("Failed to sync library from PSN JSON: " + e.getMessage());
        }
    }

    private String extractBoxArtUrl(JsonNode title) {
        String url = null;
        JsonNode displayImage = title.path("displayImage");
        if (displayImage.isArray() && displayImage.size() > 0) {
            JsonNode first = displayImage.get(0);
            if (first.has("url")) url = first.path("url").asText(null);
        }
        if (url == null && displayImage.isTextual()) url = displayImage.asText(null);
        if (url == null && displayImage.isObject() && displayImage.has("url")) url = displayImage.path("url").asText(null);
        
        if (url == null) {
            JsonNode images = title.path("images");
            if (images.isArray()) {
                for (JsonNode img : images) {
                    if (img.has("url")) {
                        String type = img.path("type").asText("");
                        if ("BoxArt".equals(type) || "Poster".equals(type) || type.isEmpty()) {
                            url = img.path("url").asText(null);
                            break;
                        }
                    }
                }
                if (url == null && images.size() > 0 && images.get(0).has("url")) {
                    url = images.get(0).path("url").asText(null);
                }
            }
        }
        
        if (url == null) {
            JsonNode img = title.path("image");
            if (!img.isMissingNode() && img.has("url")) url = img.path("url").asText(null);
        }
        
        if (url == null) {
            JsonNode imageUrl = title.path("imageUrl");
            if (imageUrl.isTextual()) url = imageUrl.asText(null);
        }

        return ensureAbsoluteHttpsUrl(url);
    }

    private String wrapInProxy(String absoluteUrl) {
        if (absoluteUrl != null && absoluteUrl.contains("xboxlive.com")) {
            try {
                return "/api/proxy/image?url=" + java.net.URLEncoder.encode(absoluteUrl, "UTF-8");
            } catch (java.io.UnsupportedEncodingException e) {
                return absoluteUrl;
            }
        }
        return absoluteUrl;
    }

    public String ensureAbsoluteHttpsUrl(String url) {
        if (url == null || url.isBlank()) return null;
        String result = url;
        
        // Fix background=0x parameter which causes 400 Bad Request on Microsoft EDS
        if (result.contains("background=0x")) {
            result = result.replace("background=0x", "background=");
        }

        // Already absolute
        if (result.startsWith("http://") || result.startsWith("https://")) {
            result = result.replace("http://", "https://");
        }
        // Protocol-relative
        else if (result.startsWith("//")) {
            result = "https:" + result;
        }
        // Root-relative
        else if (result.startsWith("/")) {
            result = "https://images-eds-ssl.xboxlive.com" + result;
        }
        // Domain-relative (starts with images-eds...)
        else if (result.startsWith("images-eds-ssl.xboxlive.com")) {
            result = "https://" + result;
        }
        // Xbox EDS tokens
        else if (result.startsWith("_ypRc") || result.startsWith("7OTV")) {
            try {
                // Ensure token is safe for URL param
                String encodedToken = java.net.URLEncoder.encode(result, "UTF-8");
                result = "https://images-eds-ssl.xboxlive.com/image?url=" + encodedToken + "&format=png&h=400&w=300";
            } catch (java.io.UnsupportedEncodingException e) {
                result = "https://images-eds-ssl.xboxlive.com/image?url=" + result + "&format=png&h=400&w=300";
            }
        }
        // If it looks like a domain but no protocol
        else if (result.contains("xboxlive.com") || result.contains("xbox.com")) {
            result = "https://" + result;
        }

        return wrapInProxy(result);
    }

    /**
     * Returns a friend's library immediately from cache (stale-while-revalidate).
     * If cache is missing, blocks on first fetch. If stale, serves old data and refreshes in background.
     */
    public Mono<String> getFriendLibrary(String targetXuid, String uhs, String xstsToken) {
        String cacheId = targetXuid + "_LIBRARY_UNIFIED";

        return Mono.fromCallable(() -> cachedXboxDataRepository.findById(cacheId))
                .flatMap(cacheOpt -> {
                    if (cacheOpt.isPresent()) {
                        CachedXboxData cache = cacheOpt.get();
                        boolean stale = cache.getUpdatedAt().isBefore(OffsetDateTime.now().minusMinutes(CACHE_MINUTES));
                        if (stale) {
                            fetchAndCacheFriendLibrary(targetXuid, uhs, xstsToken, cacheId)
                                    .subscribeOn(Schedulers.boundedElastic())
                                    .subscribe(
                                            r -> {},
                                            e -> System.err.println("Background friend library refresh error [" + targetXuid + "]: " + e.getMessage())
                                    );
                        }
                        return Mono.just(cache.getJsonData());
                    }
                    // No cache yet — first load, must wait for fetch
                    return fetchAndCacheFriendLibrary(targetXuid, uhs, xstsToken, cacheId);
                });
    }

    private Mono<String> fetchAndCacheFriendLibrary(String targetXuid, String uhs, String xstsToken, String cacheId) {
        return fetchRawFriendLibrary(targetXuid, uhs, xstsToken)
                .doOnNext(json -> {
                    CachedXboxData cache = cachedXboxDataRepository.findById(cacheId)
                            .orElse(new CachedXboxData());
                    cache.setId(cacheId);
                    cache.setXuid(targetXuid);
                    cache.setDataType("LIBRARY_UNIFIED");
                    cache.setJsonData(json);
                    cache.setUpdatedAt(OffsetDateTime.now());
                    cachedXboxDataRepository.save(cache);
                    Mono.fromRunnable(() -> upsertGamesOnlyFromFriendLibraryJson(json))
                            .subscribeOn(Schedulers.boundedElastic())
                            .subscribe(
                                    v -> {
                                    },
                                    e -> System.err.println("Friend library game upsert error: " + e.getMessage()));
                });
    }

    /**
     * Persists {@link Game} rows from a friend library JSON without touching {@link UserGame}.
     */
    private void upsertGamesOnlyFromFriendLibraryJson(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode titles = root.path("titles");
            if (!titles.isArray() || titles.size() == 0) {
                return;
            }
            for (JsonNode title : titles) {
                upsertGameFromFriendTitleNode(title);
            }
        } catch (Exception e) {
            System.err.println("Failed to parse friend library for game upsert: " + e.getMessage());
        }
    }

    private void upsertGameFromFriendTitleNode(JsonNode title) {
        String displayName = title.path("name").asText("").trim();
        if (displayName.isEmpty()) {
            displayName = "Unknown Game";
        }
        final String name = displayName;
        String boxArtUrl = extractBoxArtUrl(title);
        String steamAppId = resolveFriendSteamAppId(title);
        String xboxTitleId = resolveFriendXboxTitleId(title);
        if ((steamAppId == null || steamAppId.isEmpty()) && (xboxTitleId == null || xboxTitleId.isEmpty())) {
            return;
        }
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.util.Optional<Game> byXbox = (xboxTitleId != null && !xboxTitleId.isEmpty())
                ? gameRepository.findByXboxTitleId(xboxTitleId)
                : java.util.Optional.empty();
        java.util.Optional<Game> bySteam = (steamAppId != null && !steamAppId.isEmpty())
                ? gameRepository.findBySteamAppId(steamAppId)
                : java.util.Optional.empty();

        Game game;
        if (byXbox.isPresent()) {
            // Prefer Xbox-keyed row; merge Steam ID onto the same Game when both exist
            game = byXbox.get();
        } else if (bySteam.isPresent()) {
            game = bySteam.get();
        } else {
            game = new Game();
            if (xboxTitleId != null && !xboxTitleId.isEmpty()) {
                game.setXboxTitleId(xboxTitleId);
            }
            if (steamAppId != null && !steamAppId.isEmpty()) {
                game.setSteamAppId(steamAppId);
            }
        }
        boolean isNew = (game.getId() == null);
        if (xboxTitleId != null && !xboxTitleId.isEmpty() && (game.getXboxTitleId() == null || game.getXboxTitleId().isEmpty())) {
            game.setXboxTitleId(xboxTitleId);
        }
        if (steamAppId != null && !steamAppId.isEmpty() && (game.getSteamAppId() == null || game.getSteamAppId().isEmpty())) {
            game.setSteamAppId(steamAppId);
        }
        String achTid = extractXboxDecimalTitleIdForAchievements(title, xboxTitleId != null ? xboxTitleId : "");
        if (achTid != null) {
            game.setXboxAchievementTitleId(achTid);
        }
        game.setName(name);
        if (boxArtUrl != null && !boxArtUrl.isEmpty()) {
            game.setBoxArtUrl(boxArtUrl);
        }
        game.setUpdatedAt(now);
        Game savedGame = gameRepository.save(game);

        if (isNew || savedGame.getGenres() == null || savedGame.getDevelopers() == null || savedGame.getMetacritic() == null) {
            final java.util.UUID savedId = savedGame.getId();
            rawgService.getMetadataForGame(name, null)
                    .subscribeOn(Schedulers.boundedElastic())
                    .subscribe(meta -> {
                        if (meta != null) {
                            gameRepository.findById(savedId).ifPresent(g -> {
                                g.setGenres(meta.genres);
                                g.setDevelopers(meta.developers);
                                g.setPublishers(meta.publishers);
                                g.setReleased(meta.released);
                                g.setMetacritic(meta.metacritic);
                                gameRepository.save(g);
                            });
                        }
                    }, e -> System.err.println("Metadata fetch failed (friend) for '" + name + "': " + e.getMessage()));
        }
    }

    private String resolveFriendSteamAppId(JsonNode title) {
        if (title.has("steamAppId") && !title.path("steamAppId").asText("").isBlank()) {
            return title.path("steamAppId").asText();
        }
        String platform = title.path("platform").asText("");
        if ("Steam".equalsIgnoreCase(platform) && title.has("titleId")) {
            return title.path("titleId").asText("").isBlank() ? null : title.path("titleId").asText();
        }
        if ("Multi".equalsIgnoreCase(platform) && title.has("steamAppId")) {
            return title.path("steamAppId").asText("").isBlank() ? null : title.path("steamAppId").asText();
        }
        return null;
    }

    private String resolveFriendXboxTitleId(JsonNode title) {
        if (title.has("xboxScid") && !title.path("xboxScid").asText("").isBlank()) {
            return title.path("xboxScid").asText();
        }
        if (title.has("serviceConfigId") && !title.path("serviceConfigId").asText("").isBlank()) {
            return title.path("serviceConfigId").asText();
        }
        String platform = title.path("platform").asText("");
        if ("Xbox".equalsIgnoreCase(platform) && title.has("titleId")) {
            String tid = title.path("titleId").asText("");
            return tid.isBlank() ? null : tid;
        }
        if ("Multi".equalsIgnoreCase(platform) && title.has("xboxScid")) {
            return title.path("xboxScid").asText("").isBlank() ? null : title.path("xboxScid").asText();
        }
        return null;
    }

    private Mono<String> fetchRawFriendLibrary(String targetXuid, String uhs, String xstsToken) {
        if (targetXuid.length() >= 17 && targetXuid.startsWith("7")) {
            return steamService.getOwnedGames(targetXuid)
                    .map(this::transformSteamToUnified);
        }

        String friendSteamId = userRepository.findByXuid(targetXuid)
                .map(User::getSteamId).orElse(null);

        Mono<String> xboxGames = xboxLiveService.getUserTitleHistory(targetXuid, uhs, xstsToken);

        if (friendSteamId == null) {
            return xboxGames;
        }

        Mono<String> steamGames = steamService.getOwnedGames(friendSteamId)
                .map(this::transformSteamToUnified)
                .onErrorReturn("{\"titles\":[]}");

        return Mono.zip(xboxGames.onErrorReturn("{\"titles\":[]}"), steamGames)
                .map(tuple -> mergeFriendLibraries(tuple.getT1(), tuple.getT2()));
    }

    private String mergeFriendLibraries(String xboxJson, String steamJson) {
        try {
            JsonNode xboxRoot = objectMapper.readTree(xboxJson);
            JsonNode steamRoot = objectMapper.readTree(steamJson);
            List<Map<String, Object>> combined = new ArrayList<>();
    
            JsonNode xboxTitles = xboxRoot.path("titles");
            if (xboxTitles.isArray()) {
                for (JsonNode t : xboxTitles) {
                    combined.add(objectMapper.convertValue(t, Map.class));
                }
            }
            JsonNode steamTitles = steamRoot.path("titles");
            if (steamTitles.isArray()) {
                for (JsonNode t : steamTitles) {
                    combined.add(objectMapper.convertValue(t, Map.class));
                }
            }
            return objectMapper.writeValueAsString(Map.of("titles", groupGamesByFamily(combined)));
        } catch (Exception e) {
            System.err.println("Error merging friend libraries: " + e.getMessage());
            return xboxJson;
        }
    }

    private String transformSteamToUnified(String steamJson) {
        try {
            JsonNode root = objectMapper.readTree(steamJson);
            JsonNode gamesNode = root.path("response").path("games");
            List<Map<String, Object>> items = new ArrayList<>();

            if (gamesNode.isArray()) {
                for (JsonNode gameNode : gamesNode) {
                    String appId = gameNode.path("appid").asText("");
                    if (appId.isEmpty()) continue;

                    String name = gameNode.path("name").asText("");
                    int playTimeMinutes = gameNode.path("playtime_forever").asInt(0);

                    // Only show games with playtime to match Xbox "played games" behavior
                    if (playTimeMinutes == 0) continue;

                    Map<String, Object> titleHistory = new HashMap<>();
                    titleHistory.put("minutesPlayed", String.valueOf(playTimeMinutes));

                    Map<String, Object> item = new HashMap<>();
                    item.put("titleId", appId);
                    item.put("name", name);
                    item.put("platform", "Steam");
                    item.put("titleHistory", titleHistory);
                    
                    // Use the bigger rectangular box art (600x900) via Cloudflare CDN
                    String boxArtUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/" + appId + "/library_600x900.jpg";
                    item.put("images", List.of(Map.of("type", "BoxArt", "url", boxArtUrl)));
                    
                    items.add(item);
                }
            }

            return objectMapper.writeValueAsString(Map.of("titles", groupGamesByFamily(items)));
        } catch (Exception e) {
            System.err.println("Error transforming Steam library for friend: " + e.getMessage());
            return "{\"titles\":[]}";
        }
    }

    private Integer extractMinutesPlayed(JsonNode title) {
        JsonNode history = title.path("titleHistory");
        if (history.isMissingNode()) return null;
        JsonNode mins = history.path("minutesPlayed");
        if (mins.isMissingNode()) return null;
        try {
            return Integer.parseInt(mins.asText("0"));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private OffsetDateTime extractLastPlayedAt(JsonNode title) {
        JsonNode history = title.path("titleHistory");
        if (history.isMissingNode()) return null;
        JsonNode last = history.path("lastTimePlayed");
        if (last.isMissingNode()) return null;
        try {
            return OffsetDateTime.parse(last.asText());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Builds a JSON array of user's games (from DB) for API response.
     */
    private String buildLibraryJsonFromDb(String xuid) throws Exception {
        List<UserGame> userGames = userGameRepository.findByUserIdWithGame(xuid);
        List<Map<String, Object>> items = new ArrayList<>();
        
        for (UserGame ug : userGames) {
            Game g = ug.getGame();
            if (g == null) continue;
            
            Map<String, Object> item = new HashMap<>();
            item.put("psnBronze", ug.getPsnBronze() != null ? ug.getPsnBronze() : 0);
            item.put("psnSilver", ug.getPsnSilver() != null ? ug.getPsnSilver() : 0);
            item.put("psnGold", ug.getPsnGold() != null ? ug.getPsnGold() : 0);
            item.put("psnPlatinum", ug.getPsnPlatinum() != null ? ug.getPsnPlatinum() : 0);
            item.put("psnProgress", ug.getPsnProgress() != null ? ug.getPsnProgress() : 0);
            item.put("psnPlatform", ug.getPsnPlatform() != null ? ug.getPsnPlatform() : "PS4");

            int totalMinutes = ug.getMinutesPlayed() != null ? ug.getMinutesPlayed() : 0;
            Map<String, Object> titleHistory = new HashMap<>();
            titleHistory.put("minutesPlayed", String.valueOf(totalMinutes));
            if (ug.getLastPlayedAt() != null) {
                titleHistory.put("lastTimePlayed", ug.getLastPlayedAt().toString());
            }
            
            item.put("id", g.getId().toString()); // Database UUID
            item.put("titleId", g.getXboxTitleId() != null ? g.getXboxTitleId() : (g.getSteamAppId() != null ? g.getSteamAppId() : g.getPsnTitleId()));
            item.put("name", g.getName());
            
            boolean hasXbox = g.getXboxTitleId() != null;
            boolean hasSteam = g.getSteamAppId() != null;
            boolean hasPsn = g.getPsnTitleId() != null;

            item.put("isXbox", hasXbox);
            item.put("isSteam", hasSteam);
            item.put("isPsn", hasPsn);
            item.put("steamAppId", g.getSteamAppId());
            item.put("xboxScid", g.getXboxTitleId());
            
            String platform = "Xbox";
            int platformCount = (hasXbox ? 1 : 0) + (hasSteam ? 1 : 0) + (hasPsn ? 1 : 0);
            
            if (platformCount > 1) {
                platform = "Multi";
            } else if (hasSteam) {
                platform = "Steam";
            } else if (hasPsn) {
                platform = "PSN";
            }
            
            item.put("platform", platform);
            item.put("titleHistory", titleHistory);
            item.put("images", g.getBoxArtUrl() != null
                ? List.of(Map.of("type", "BoxArt", "url", g.getBoxArtUrl()))
                : List.of());

            if (g.getGenres() != null && !g.getGenres().isBlank()) {
                item.put("genres", java.util.Arrays.asList(g.getGenres().split(",")));
            } else {
                item.put("genres", List.of());
            }
            if (g.getDevelopers() != null && !g.getDevelopers().isBlank()) {
                item.put("developers", java.util.Arrays.asList(g.getDevelopers().split(",")));
            } else {
                item.put("developers", List.of());
            }
            if (g.getPublishers() != null && !g.getPublishers().isBlank()) {
                item.put("publishers", java.util.Arrays.asList(g.getPublishers().split(",")));
            } else {
                item.put("publishers", List.of());
            }
            item.put("released", g.getReleased() != null ? g.getReleased() : "");
            item.put("metacritic", g.getMetacritic());
            items.add(item);
        }
        
        return objectMapper.writeValueAsString(Map.of("titles", groupGamesByFamily(items)));
    }

    private List<Map<String, Object>> groupGamesByFamily(List<Map<String, Object>> titles) {
        if (titles == null || titles.isEmpty()) return titles;

        // Enrich with metadata from DB before grouping
        enrichLibraryList(titles);

        Map<String, Map<String, Object>> groups = new LinkedHashMap<>();

        for (Map<String, Object> title : titles) {
            String originalName = (String) title.get("name");
            String canonicalName = getCanonicalName(originalName);

            if (groups.containsKey(canonicalName)) {
                Map<String, Object> existing = groups.get(canonicalName);
                aggregateGameInfo(existing, title);
            } else {
                // Ensure we use the clean canonical name for the display
                title.put("name", canonicalName);
                groups.put(canonicalName, title);
            }
        }

        return new ArrayList<>(groups.values());
    }

    private String getCanonicalName(String name) {
        if (name == null) return "Unknown Game";
        String lower = name.toLowerCase();

        // Special Rule: Minecraft Family
        if (lower.contains("minecraft") && !lower.contains("dungeons") && !lower.contains("legends")) {
            return "Minecraft";
        }

        // Generic Deduplication (Case-insensitive match, trimming platform noise)
        String clean = name.replaceAll("(?i)\\s+for\\s+Windows$", "")
                           .replaceAll("(?i)\\s+for\\s+Nintendo\\s+Switch$", "")
                           .replaceAll("(?i)\\s+\\(PC\\)$", "")
                           .replaceAll("(?i)\\s+Edition$", "")
                           .trim();
        
        return clean;
    }

    private void aggregateGameInfo(Map<String, Object> existing, Map<String, Object> incoming) {
        // Aggregate Playtime
        Map<String, String> existingHistory = (Map<String, String>) existing.get("titleHistory");
        Map<String, String> incomingHistory = (Map<String, String>) incoming.get("titleHistory");

        if (existingHistory != null && incomingHistory != null) {
            int eMins = Integer.parseInt(existingHistory.getOrDefault("minutesPlayed", "0"));
            int iMins = Integer.parseInt(incomingHistory.getOrDefault("minutesPlayed", "0"));
            existingHistory.put("minutesPlayed", String.valueOf(eMins + iMins));
            
            // Latest Play Date
            String eLast = existingHistory.get("lastTimePlayed");
            String iLast = incomingHistory.get("lastTimePlayed");
            if (iLast != null && (eLast == null || iLast.compareTo(eLast) > 0)) {
                existingHistory.put("lastTimePlayed", iLast);
            }
        }

        // Merge Platform Flags
        if (incoming.containsKey("isXbox") && (boolean) incoming.get("isXbox")) existing.put("isXbox", true);
        if (incoming.containsKey("isSteam") && (boolean) incoming.get("isSteam")) existing.put("isSteam", true);
        if (incoming.containsKey("isPsn") && (boolean) incoming.get("isPsn")) existing.put("isPsn", true);

        // Preference order for platform display name if merged: Xbox > Steam > PSN
        if ((boolean) existing.getOrDefault("isXbox", false)) existing.put("platform", "Xbox");
        else if ((boolean) existing.getOrDefault("isSteam", false)) existing.put("platform", "Steam");
        else if ((boolean) existing.getOrDefault("isPsn", false)) existing.put("platform", "PSN");

        // Merge Metadata (Genres, Developers, Publishers, Released, Metacritic)
        if (incoming.get("genres") != null && ((List<?>) incoming.get("genres")).size() > 0) {
            existing.put("genres", incoming.get("genres"));
        }
        if (incoming.get("developers") != null && ((List<?>) incoming.get("developers")).size() > 0) {
            existing.put("developers", incoming.get("developers"));
        }
        if (incoming.get("publishers") != null && ((List<?>) incoming.get("publishers")).size() > 0) {
            existing.put("publishers", incoming.get("publishers"));
        }
        if (incoming.get("released") != null && !((String) incoming.get("released")).isEmpty()) {
            existing.put("released", incoming.get("released"));
        }
        if (incoming.get("metacritic") != null) {
            existing.put("metacritic", incoming.get("metacritic"));
        }
    }

    public Mono<String> getRecommendedGames(String xuid) {
        return getRecommendedGames(xuid, "", "default");
    }

    public Mono<String> getRecommendedGames(String xuid, String genre, String sortBy) {
        return Mono.fromCallable(() -> {
            Pageable topThree = PageRequest.of(0, 3);
            List<Game> games;

            // Determine which query to use based on sortBy parameter
            if ("alphabetical".equalsIgnoreCase(sortBy)) {
                games = gameRepository.findRecommendedGamesByGenreOrderByName(xuid, genre, topThree);
            } else if ("timePlayed".equalsIgnoreCase(sortBy)) {
                games = gameRepository.findRecommendedGamesByGenreOrderByTimePlayed(xuid, genre, topThree);
            } else {
                // Default sort
                games = gameRepository.findRecommendedGamesByGenre(xuid, genre, topThree);
            }
            
            List<Map<String, Object>> items = new ArrayList<>();
            for (Game g : games) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", g.getId().toString()); // Internal UUID
                item.put("titleId", g.getXboxTitleId() != null ? g.getXboxTitleId() : (g.getSteamAppId() != null ? g.getSteamAppId() : g.getPsnTitleId()));
                item.put("scid", g.getXboxTitleId());
                item.put("steamAppId", g.getSteamAppId());
                item.put("psnTitleId", g.getPsnTitleId());
                item.put("name", g.getName());
                
                if (g.getGenres() != null && !g.getGenres().isBlank()) {
                    item.put("genres", java.util.Arrays.asList(g.getGenres().split(",")));
                } else {
                    item.put("genres", List.of());
                }
                if (g.getDevelopers() != null && !g.getDevelopers().isBlank()) {
                    item.put("developers", java.util.Arrays.asList(g.getDevelopers().split(",")));
                } else {
                    item.put("developers", List.of());
                }
                if (g.getPublishers() != null && !g.getPublishers().isBlank()) {
                    item.put("publishers", java.util.Arrays.asList(g.getPublishers().split(",")));
                } else {
                    item.put("publishers", List.of());
                }
                item.put("released", g.getReleased() != null ? g.getReleased() : "");
                item.put("metacritic", g.getMetacritic());
                
                // Platform Flags
                item.put("isXbox", g.getXboxTitleId() != null);
                item.put("isSteam", g.getSteamAppId() != null);
                item.put("isPsn", g.getPsnTitleId() != null);

                String platform = "Xbox";
                if (g.getSteamAppId() != null && g.getXboxTitleId() == null) platform = "Steam";
                else if (g.getPsnTitleId() != null && g.getXboxTitleId() == null && g.getSteamAppId() == null) platform = "PSN";
                else if ((g.getXboxTitleId() != null && g.getSteamAppId() != null) || (g.getXboxTitleId() != null && g.getPsnTitleId() != null) || (g.getSteamAppId() != null && g.getPsnTitleId() != null)) {
                    platform = "Multi";
                }
                item.put("platform", platform);

                item.put("images", g.getBoxArtUrl() != null 
                    ? List.of(Map.of("type", "BoxArt", "url", g.getBoxArtUrl())) 
                    : List.of());
                items.add(item);
            }
            return objectMapper.writeValueAsString(Map.of("titles", items));
        }).subscribeOn(Schedulers.boundedElastic());
    }
    private void syncPsnTrophySummaryFromJson(String xuid, String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode summaries = root.path("summaries");
            if (!summaries.isArray()) return;

            for (JsonNode summary : summaries) {
                String npCommId = summary.path("npCommunicationId").asText();
                if (npCommId == null || npCommId.isEmpty()) continue;

                gameRepository.findByPsnTitleId(npCommId).ifPresent(game -> {
                    userGameRepository.findByUserIdAndGameId(xuid, game.getId()).ifPresent(ug -> {
                        ug.setPsnProgress(summary.path("progress").asInt(0));
                        JsonNode earned = summary.path("earnedTrophies");
                        ug.setPsnBronze(earned.path("bronze").asInt(0));
                        ug.setPsnSilver(earned.path("silver").asInt(0));
                        ug.setPsnGold(earned.path("gold").asInt(0));
                        ug.setPsnPlatinum(earned.path("platinum").asInt(0));
                        userGameRepository.save(ug);
                    });
                });
            }
        } catch (Exception e) {
            System.err.println("Failed to sync PSN trophy summary: " + e.getMessage());
        }
    }

    private java.util.Optional<Game> findGameByNormalizedName(String name) {
        String normalizedInput = normalizeName(name);
        if (normalizedInput.isEmpty()) return java.util.Optional.empty();

        return gameRepository.findAll().stream()
                .filter(g -> normalizeName(g.getName()).equalsIgnoreCase(normalizedInput))
                .findFirst();
    }

    private String normalizeName(String name) {
        if (name == null) return "";
        return name.toLowerCase()
                .replaceAll("[™®©]", "") // Remove trademark/copyright symbols
                .replaceAll("[:\\-]", " ") // Replace colons/hyphens with space
                .replaceAll("\\s+", " ") // Normalize whitespace
                .trim();
    }

    private void enrichLibraryList(List<Map<String, Object>> titles) {
        for (Map<String, Object> title : titles) {
            boolean needsMetadata = title.get("genres") == null || 
                                   (title.get("genres") instanceof List && ((List<?>) title.get("genres")).isEmpty());
            if (needsMetadata) {
                String xboxId = (String) title.get("xboxScid");
                if (xboxId == null && !"Steam".equals(title.get("platform"))) xboxId = (String) title.get("titleId"); 
                String steamId = (String) title.get("steamAppId");
                if (steamId == null && "Steam".equals(title.get("platform"))) steamId = (String) title.get("titleId");
                
                Game game = null;
                if (steamId != null && !steamId.isBlank()) game = gameRepository.findBySteamAppId(steamId).orElse(null);
                if (game == null && xboxId != null && !xboxId.isBlank()) game = gameRepository.findByXboxTitleId(xboxId).orElse(null);
                
                if (game != null) {
                    if (game.getGenres() != null && !game.getGenres().isBlank()) {
                        title.put("genres", java.util.Arrays.asList(game.getGenres().split(",")));
                        if (game.getDevelopers() != null && !game.getDevelopers().isBlank()) title.put("developers", java.util.Arrays.asList(game.getDevelopers().split(",")));
                        if (game.getPublishers() != null && !game.getPublishers().isBlank()) title.put("publishers", java.util.Arrays.asList(game.getPublishers().split(",")));
                        if (game.getReleased() != null) title.put("released", game.getReleased());
                        if (game.getMetacritic() != null) title.put("metacritic", game.getMetacritic());
                    } else {
                        // Trigger background enrichment if metadata is missing
                        final java.util.UUID savedId = game.getId();
                        final String finalName = game.getName();
                        final String finalSteamId = steamId;
                        rawgService.getMetadataForGame(finalName, finalSteamId)
                                .subscribeOn(Schedulers.boundedElastic())
                                .subscribe(meta -> {
                                    if (meta != null && meta.genres != null && !meta.genres.isBlank()) {
                                        gameRepository.findById(savedId).ifPresent(g -> {
                                            g.setGenres(meta.genres);
                                            g.setDevelopers(meta.developers);
                                            g.setPublishers(meta.publishers);
                                            g.setReleased(meta.released);
                                            g.setMetacritic(meta.metacritic);
                                            gameRepository.save(g);
                                        });
                                    }
                                }, e -> System.err.println("Background enrichment failed for '" + finalName + "': " + e.getMessage()));
                    }
                }
            }
        }
    }
}