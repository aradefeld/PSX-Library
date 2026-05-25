package com.xbox.xbox.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "game_clips")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GameClip {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @Column(name = "clip_id", nullable = false, unique = true)
    private String clipId;

    @Column(name = "xuid", nullable = false)
    private String xuid;

    @Column(name = "title_id")
    private String titleId;

    @Column(name = "clip_url", columnDefinition = "text")
    private String clipUrl;

    @Column(name = "thumbnail_url", columnDefinition = "text")
    private String thumbnailUrl;

    @Column(name = "duration")
    private Integer duration;

    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
