package com.xbox.xbox.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xbox.xbox.model.User;
import com.xbox.xbox.repository.UserGameRepository;
import com.xbox.xbox.repository.UserRepository;
import com.xbox.xbox.service.LibraryService;
import com.xbox.xbox.service.PsnService;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.OffsetDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/psn")
public class PsnController {

    private final PsnService psnService;
    private final UserRepository userRepository;
    private final UserGameRepository userGameRepository;
    private final LibraryService libraryService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PsnController(PsnService psnService, UserRepository userRepository, 
                         UserGameRepository userGameRepository, LibraryService libraryService) {
        this.psnService = psnService;
        this.userRepository = userRepository;
        this.userGameRepository = userGameRepository;
        this.libraryService = libraryService;
    }

    /**
     * Step 1: Redirects user to Sony's OAuth page to get an access code.
     * The PSN OAuth URL requires the user to log in and grants an authorization code.
     */
    @GetMapping("/login")
    public ResponseEntity<Void> psnLogin() {
        // Sony's OAuth 2.0 endpoint for PSN
        String redirectUri = "com.scee.psxandroid.scecompcall://redirect";
        String psnAuthUrl = "https://ca.account.sony.com/api/authz/v3/oauth/authorize"
                + "?access_type=offline"
                + "&client_id=09515159-7237-4370-9b40-3806e67c0891"
                + "&response_type=code"
                + "&redirect_uri=" + redirectUri
                + "&scope=psn:mobile.v2.core+psn:clientapp";

        return ResponseEntity.status(302)
                .header("Location", psnAuthUrl)
                .build();
    }

    /**
     * Step 2: Called by the frontend after it receives the auth code from the OAuth redirect.
     * Exchanges the code for tokens, saves the payload, and triggers a library sync.
     */
    @PostMapping("/link")
    public Mono<ResponseEntity<Map<String, Object>>> linkPsn(
            @RequestHeader("X-XUID") String xuid,
            @RequestBody Map<String, String> body) {

        String accessCode = body.get("accessCode");
        String npsso = body.get("npsso");
        if ((accessCode == null || accessCode.isBlank()) && (npsso == null || npsso.isBlank())) {
            return Mono.just(ResponseEntity.badRequest()
                    .body(Map.of("error", "accessCode or npsso is required")));
        }

        return psnService.exchangeAuthCodeOrNpsso(accessCode, npsso)
                .flatMap(authPayload -> {
                    // Extract onlineId from the library response (profile)
                    return psnService.fetchLibrary(authPayload)
                            .flatMap(libraryJson -> Mono.fromCallable(() -> {
                                String onlineId = psnService.extractOnlineId(libraryJson);

                                // Save auth payload and psnId to user
                                User user = userRepository.findByXuid(xuid)
                                        .orElseThrow(() -> new RuntimeException("User not found: " + xuid));
                                user.setPsnAuthPayload(authPayload);
                                user.setPsnId(onlineId);
                                user.setUpdatedAt(OffsetDateTime.now());
                                userRepository.save(user);

                                // Trigger a background library sync to add PSN games
                                libraryService.syncPsnLibrary(xuid, libraryJson)
                                        .subscribeOn(Schedulers.boundedElastic())
                                        .subscribe(
                                                r -> {},
                                                e -> System.err.println("PSN sync error: " + e.getMessage())
                                        );

                                return ResponseEntity.ok(Map.<String, Object>of(
                                        "success", true,
                                        "onlineId", onlineId != null ? onlineId : "Unknown"
                                ));
                            }).subscribeOn(Schedulers.boundedElastic()));
                })
                .onErrorResume(e -> {
                    System.err.println("PSN link error: " + e.getMessage());
                    return Mono.just(ResponseEntity.status(500)
                            .body(Map.of("error", "Failed to link PSN: " + e.getMessage())));
                });
    }

    /**
     * Returns the linked PSN onlineId for a user.
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getPsnStatus(@RequestHeader("X-XUID") String xuid) {
        return userRepository.findByXuid(xuid)
                .map(user -> ResponseEntity.ok(Map.<String, Object>of(
                        "linked", user.getPsnId() != null,
                        "onlineId", user.getPsnId() != null ? user.getPsnId() : ""
                )))
                .orElse(ResponseEntity.ok(Map.of("linked", false, "onlineId", "")));
    }

    /**
     * Unlinks the PSN account and deletes associated PSN games from the user's library.
     */
    @Transactional
    @PostMapping("/unlink")
    public ResponseEntity<Map<String, Object>> unlinkPsn(@RequestHeader("X-XUID") String xuid) {
        return userRepository.findByXuid(xuid)
                .map(user -> {
                    // 1. Delete user_game entries for PSN games
                    userGameRepository.deleteByUserIdAndGamePsnTitleIdNotNull(xuid);

                    // 2. Clear PSN fields on user
                    user.setPsnId(null);
                    user.setPsnAuthPayload(null);
                    user.setUpdatedAt(OffsetDateTime.now());
                    userRepository.save(user);

                    return ResponseEntity.ok(Map.<String, Object>of("success", true));
                })
                .orElse(ResponseEntity.status(404).body(Map.of("error", "User not found")));
    }
}
