// backend/src/main/java/com/xbox/xbox/model/UserGame.java
package com.xbox.xbox.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "user_games")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserGame {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private String userId;  // xuid - matches User.id

    @Column(name = "game_id", nullable = false)
    private UUID gameId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_id", insertable = false, updatable = false)
    private Game game;  // optional: for joins; don't use for insert/update

    @Column(name = "minutes_played")
    private Integer minutesPlayed;

    @Column(name = "xbox_minutes")
    private Integer xboxMinutes;

    @Column(name = "steam_minutes")
    private Integer steamMinutes;

    @Column(name = "psn_minutes")
    private Integer psnMinutes;

    @Column(name = "psn_bronze")
    private Integer psnBronze;

    @Column(name = "psn_silver")
    private Integer psnSilver;

    @Column(name = "psn_gold")
    private Integer psnGold;

    @Column(name = "psn_platinum")
    private Integer psnPlatinum;

    @Column(name = "psn_progress")
    private Integer psnProgress;

    @Column(name = "psn_platform")
    private String psnPlatform;

    @Column(name = "last_played_at")
    private OffsetDateTime lastPlayedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}