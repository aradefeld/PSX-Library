package com.xbox.xbox.model;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "libraries") // or user_library, up to you
public class Library {
    @Id
    @Column(name = "id", nullable = false)
    private String id; 
    @Column(name = "xuid", nullable = false, unique = true)
    private String xuid;
    @Lob
    @Column(name = "library_json", nullable = false)
    private String libraryJson; // raw JSON from Titlehub/userstats merge
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}