package com.xbox.xbox.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xbox.xbox.model.Game;
import com.xbox.xbox.model.User;
import com.xbox.xbox.repository.GameRepository;
import com.xbox.xbox.repository.UserRepository;
import com.xbox.xbox.util.XboxLiveTitleIdUtil;
import com.xbox.xbox.service.PsnService;
import com.xbox.xbox.service.SteamAchievementService;
import com.xbox.xbox.service.XboxLiveService;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.Objects;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/games")
public class AchievementController {

    private final GameRepository gameRepository;
    private final UserRepository userRepository;
    private final XboxLiveService xboxLiveService;
    private final SteamAchievementService steamAchievementService;
    private final PsnService psnService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AchievementController(GameRepository gameRepository, 
                                 UserRepository userRepository,
                                 XboxLiveService xboxLiveService,
                                 SteamAchievementService steamAchievementService,
                                 PsnService psnService) {
        this.gameRepository = gameRepository;
        this.userRepository = userRepository;
        this.xboxLiveService = xboxLiveService;
        this.steamAchievementService = steamAchievementService;
        this.psnService = psnService;
    }

    @GetMapping("/{gameId}/achievements")
    public Mono<String> getUnifiedAchievements(
            @PathVariable UUID gameId,
            @RequestHeader("X-XUID") String xuid,
            @RequestHeader("X-UHS") String uhs,
            @RequestHeader("X-XSTS-Token") String xstsToken) {

        return Mono.fromCallable(() -> gameRepository.findById(gameId))
                .flatMap(gameOpt -> {
                    if (gameOpt.isEmpty()) {
                        System.out.println("Game not found in database for ID: " + gameId);
                        return Mono.just("{\"achievements\":[]}");
                    }
                    Game game = gameOpt.get();
                    System.out.println("Fetching unified achievements for game: " + game.getName() + " (ID: " + gameId + ")");
                    List<Mono<String>> achievementMonos = new ArrayList<>();

                    // 1. Xbox: title id must match title hub (same as getGameDetails) — SCID tail heuristic is often wrong
                    if (game.getXboxTitleId() != null && !game.getXboxTitleId().isEmpty()) {
                        achievementMonos.add(
                                xboxLiveService
                                        .getDecimalTitleIdForServiceConfigId(
                                                xuid, uhs, xstsToken, game.getXboxTitleId())
                                        .filter(Objects::nonNull)
                                        .filter(s -> !s.isBlank())
                                        .switchIfEmpty(Mono.defer(() -> {
                                            String d = game.getXboxAchievementTitleId();
                                            if (d != null && !d.isEmpty()) {
                                                return Mono.just(d);
                                            }
                                            String h = XboxLiveTitleIdUtil.decimalTitleIdFromScidHeuristic(
                                                    game.getXboxTitleId());
                                            return h != null ? Mono.just(h) : Mono.empty();
                                        }))
                                        .flatMap(tid -> {
                                            System.out.println(
                                                    "Xbox achievements: titleId="
                                                            + tid
                                                            + " scid="
                                                            + game.getXboxTitleId()
                                                            + " ("
                                                            + game.getName()
                                                            + ")");
                                            return xboxLiveService
                                                    .getAchievements(xuid, uhs, xstsToken, tid)
                                                    .onErrorResume(
                                                            e -> {
                                                                System.err.println(
                                                                        "Xbox achievements call failed: "
                                                                                + e.getMessage());
                                                                return Mono.just("{\"achievements\":[]}");
                                                            });
                                        })
                                        .defaultIfEmpty("{\"achievements\":[]}"));
                    }

                    // 2. Steam Achievements
                    if (game.getSteamAppId() != null && !game.getSteamAppId().isEmpty()) {
                        User user = userRepository.findById(xuid).orElse(null);
                        if (user != null && user.getSteamId() != null) {
                            System.out.println("Adding Steam achievements mono for AppID: " + game.getSteamAppId());
                            achievementMonos.add(steamAchievementService.getSteamAchievements(user.getSteamId(), game.getSteamAppId())
                                .onErrorResume(e -> {
                                    System.err.println("Steam achievements call failed: " + e.getMessage());
                                    return Mono.just("{\"achievements\":[]}");
                                }));
                        }
                    }

                    // 3. PSN Trophies
                    if (game.getPsnTitleId() != null && !game.getPsnTitleId().isEmpty()) {
                        User user = userRepository.findById(xuid).orElse(null);
                        if (user != null && user.getPsnAuthPayload() != null) {
                            System.out.println("Adding PSN trophies mono for NPCommID: " + game.getPsnTitleId());
                            achievementMonos.add(psnService.fetchTrophies(user.getPsnAuthPayload(), game.getPsnTitleId())
                                .onErrorResume(e -> {
                                    System.err.println("PSN trophies call failed: " + e.getMessage());
                                    return Mono.just("{\"trophies\":[]}");
                                }));
                        } else {
                            System.out.println("PSN title ID present but user has no PSN auth payload or user not found.");
                        }
                    }

                    if (achievementMonos.isEmpty()) {
                        System.out.println("No achievement providers found for this game.");
                        return Mono.just("{\"achievements\":[]}");
                    }

                    return Mono.zip(achievementMonos, results -> {
                        ObjectNode root = objectMapper.createObjectNode();
                        ArrayNode masterArray = root.putArray("achievements");

                        for (Object result : results) {
                            String json = (String) result;
                            try {
                                JsonNode node = objectMapper.readTree(json);
                                
                                // Check for refreshed PSN auth
                                if (node.has("refreshedAuth")) {
                                    System.out.println("PSN service returned refreshed auth. Saving to database for XUID: " + xuid);
                                    String newPayload = objectMapper.writeValueAsString(node.get("refreshedAuth"));
                                    userRepository.findById(xuid).ifPresent(u -> {
                                        u.setPsnAuthPayload(newPayload);
                                        userRepository.save(u);
                                    });
                                }

                                // Xbox and Steam use "achievements" array, PSN might use "trophies"
                                JsonNode achList = node.has("achievements") ? node.get("achievements") : node.get("trophies");
                                if (achList != null && achList.isArray()) {
                                    for (JsonNode ach : achList) {
                                        masterArray.add(ach);
                                    }
                                }
                            } catch (Exception e) {
                                System.err.println("Error merging achievements: " + e.getMessage());
                            }
                        }
                        System.out.println("Unified achievements returned " + masterArray.size() + " items for game " + gameId);
                        return root.toString();
                    });
                });
    }
}
