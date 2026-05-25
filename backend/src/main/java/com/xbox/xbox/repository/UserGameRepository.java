// backend/src/main/java/com/xbox/xbox/repository/UserGameRepository.java
package com.xbox.xbox.repository;

import com.xbox.xbox.model.UserGame;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserGameRepository extends JpaRepository<UserGame, UUID> {

    List<UserGame> findByUserId(String userId);

    boolean existsByUserId(String userId);

    /**
     * Returns the most recent updated_at for any user_game for this user.
     * Used to decide if we need to refresh from Xbox (stale if > 5 min).
     */
    @Query("SELECT MAX(ug.updatedAt) FROM UserGame ug WHERE ug.userId = :userId")
    Optional<OffsetDateTime> findLatestUpdatedAtByUserId(String userId);

    Optional<UserGame> findByUserIdAndGameId(String userId, UUID gameId);

    @Query("SELECT ug FROM UserGame ug JOIN FETCH ug.game g WHERE ug.userId = :userId")
    List<UserGame> findByUserIdWithGame(String userId);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM UserGame ug WHERE ug.userId = :userId AND ug.game.id IN (SELECT g.id FROM Game g WHERE g.psnTitleId IS NOT NULL)")
    void deleteByUserIdAndGamePsnTitleIdNotNull(String userId);
}