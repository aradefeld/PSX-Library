package com.xbox.xbox.controller;

import com.xbox.xbox.service.RawgService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/rawg")
public class RawgController {

    private final RawgService rawgService;

    public RawgController(RawgService rawgService) {
        this.rawgService = rawgService;
    }

    @GetMapping("/genres")
    public Mono<List<String>> getGenres(@RequestParam String name) {
        return rawgService.getGenresForGame(name)
                .map(response -> Arrays.asList(response.split(",")));
    }
}
