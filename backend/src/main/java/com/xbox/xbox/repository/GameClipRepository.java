package com.xbox.xbox.repository;

import com.xbox.xbox.model.GameClip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GameClipRepository extends JpaRepository<GameClip, UUID> {
    List<GameClip> findByXuid(String xuid);
    Optional<GameClip> findByClipId(String clipId);
}
