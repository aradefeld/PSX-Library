package com.xbox.xbox.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * CORS-free image fetch for the frontend. Use servlet-friendly {@code byte[]} bodies, not
 * {@code Mono<Flux<DataBuffer>>}, so Spring MVC can serialize the response.
 */
@RestController
public class ProxyController {

    private static final Duration FETCH_TIMEOUT = Duration.ofSeconds(30);

    private final WebClient webClient;

    public ProxyController() {
        this.webClient = WebClient.builder()
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(10 * 1024 * 1024)) // 10MB limit
                .build();
    }

    @GetMapping("/api/proxy/image")
    public ResponseEntity<byte[]> proxyImage(@RequestParam String url) {
        // Do not double-decode: Spring has already applied application/x-www-form-urlencoded decoding.
        if (!isSafeUrl(url)) {
            return ResponseEntity.badRequest().build();
        }
        try {
            ResponseEntity<byte[]> out = webClient.get()
                    .uri(url)
                    .header(HttpHeaders.USER_AGENT, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("X-Xbox-Sandbox", "RETAIL")
                    .exchangeToMono(response -> {
                        if (response.statusCode().is2xxSuccessful()) {
                            MediaType contentType = response.headers().contentType().orElse(MediaType.IMAGE_JPEG);
                            return response.bodyToMono(byte[].class)
                                    .map(bytes -> ResponseEntity.status(response.statusCode())
                                            .contentType(contentType)
                                            .header(HttpHeaders.CACHE_CONTROL, "public, max-age=604800, immutable")
                                            .body(bytes));
                        }
                        return response.releaseBody().then(
                                Mono.fromCallable(() -> ResponseEntity.status(response.statusCode()).<byte[]>build())
                        );
                    })
                    .block(FETCH_TIMEOUT);
            return out != null ? out : ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).build();
        } catch (Exception e) {
            System.err.println("Proxy error for URL [" + url + "]: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private boolean isSafeUrl(String url) {
        return url.contains("xboxlive.com")
                || url.contains("xbox.com")
                || url.contains("steamstatic.com")
                || url.contains("placehold.co")
                || url.contains("psnprofiles.com");
    }
}
