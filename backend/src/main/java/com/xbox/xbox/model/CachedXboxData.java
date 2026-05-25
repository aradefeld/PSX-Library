package com.xbox.xbox.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "cached_xbox_data")
public class CachedXboxData {

    @Id
    private String id; // Format: {xuid}_{dataType}

    @Column(nullable = false)
    private String xuid;

    @Column(name = "data_type", nullable = false)
    private String dataType; // e.g., LIBRARY_UNIFIED, FRIENDS, FRIENDS_MERGED

    @Column(name = "json_data", columnDefinition = "TEXT")
    private String jsonData;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    public CachedXboxData() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getXuid() { return xuid; }
    public void setXuid(String xuid) { this.xuid = xuid; }

    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType; }

    public String getJsonData() { return jsonData; }
    public void setJsonData(String jsonData) { this.jsonData = jsonData; }

    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
