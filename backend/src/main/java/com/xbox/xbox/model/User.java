package com.xbox.xbox.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @Column(name = "id", nullable = false)
    private String id;

    @Column(name = "email")
    private String email;

    @Column(name = "username")
    private String username;

    @Column(name = "xuid")
    private String xuid;

    @Column(name = "steam_id")
    private String steamId;

    @Column(name = "gamerpic_url")
    private String gamerpicUrl;

    @Column(name = "psn_auth_payload", columnDefinition = "TEXT")
    private String psnAuthPayload;

    @Column(name = "psn_id")
    private String psnId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}