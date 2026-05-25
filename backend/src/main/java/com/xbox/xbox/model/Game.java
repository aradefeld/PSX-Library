package com.xbox.xbox.model;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.UUID;
@Entity
@Table(name = "games")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Game {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @Column(name = "xbox_title_id")
    private String xboxTitleId;

    /**
     * Decimal Xbox "titleId" for {@code achievements.xboxlive.com/.../achievements?titleId=...}.
     * This is <strong>not</strong> the same as {@link #xboxTitleId}, which stores the service config (SCID) UUID.
     */
    @Column(name = "xbox_achievement_title_id")
    private String xboxAchievementTitleId;

    @Column(name = "steam_app_id")
    private String steamAppId;

    @Column(name = "psn_title_id")
    private String psnTitleId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;
    
    @Column(name = "box_art_url", columnDefinition = "text")
    private String boxArtUrl;

    @Column(name = "genres", columnDefinition = "text")
    private String genres; // comma-separated genre list, e.g. "Action,RPG,Shooter"

    @Column(name = "developers", columnDefinition = "text")
    private String developers;

    @Column(name = "publishers", columnDefinition = "text")
    private String publishers;

    @Column(name = "released")
    private String released;

    @Column(name = "metacritic")
    private Integer metacritic;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}