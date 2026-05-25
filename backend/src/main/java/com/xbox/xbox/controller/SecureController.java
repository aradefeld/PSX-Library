package com.xbox.xbox.controller;

import com.xbox.xbox.service.XboxLiveService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/")
public class SecureController {

    private final XboxLiveService xboxLiveService;

    public SecureController(XboxLiveService xboxLiveService) {
        this.xboxLiveService = xboxLiveService;
    }

    @GetMapping("/secure-data")
    public Mono<Map<String, String>> getSecureData(@AuthenticationPrincipal Jwt jwt) {
        String auth0IdToken = jwt.getTokenValue();
        System.out.println("Received validated Auth0 ID Token: " + auth0IdToken);
        return Mono.just(Map.of("message", "Secure data accessed successfully with ID Token.", "auth0IdToken", auth0IdToken));
    }
}
