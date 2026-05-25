// backend/src/main/java/com/xbox/xbox/repository/GameRepository.java
package com.xbox.xbox.repository;

import com.xbox.xbox.model.Game;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameRepository extends JpaRepository<Game, UUID> {
    Optional<Game> findByXboxTitleId(String xboxTitleId);
    Optional<Game> findBySteamAppId(String steamAppId);
    Optional<Game> findByPsnTitleId(String psnTitleId);
    Optional<Game> findByNameIgnoreCase(String name);

    @Query("SELECT g FROM Game g JOIN UserGame ug ON g.id = ug.gameId " +
           "WHERE ug.userId != :userId AND g.id NOT IN (SELECT ug2.gameId FROM UserGame ug2 WHERE ug2.userId = :userId) " +
           "GROUP BY g.id " +
           "ORDER BY SUM(COALESCE(ug.minutesPlayed, 0)) DESC, COUNT(ug.userId) DESC")
    List<Game> findRecommendedGames(@Param("userId") String userId, Pageable pageable);

    @Query("SELECT g FROM Game g JOIN UserGame ug ON g.id = ug.gameId " +
           "WHERE ug.userId != :userId AND g.id NOT IN (SELECT ug2.gameId FROM UserGame ug2 WHERE ug2.userId = :userId) " +
           "AND (g.genres LIKE %:genre% OR :genre = '') " +
           "GROUP BY g.id " +
           "ORDER BY SUM(COALESCE(ug.minutesPlayed, 0)) DESC, COUNT(ug.userId) DESC")
    List<Game> findRecommendedGamesByGenre(@Param("userId") String userId, @Param("genre") String genre, Pageable pageable);

    @Query("SELECT g FROM Game g JOIN UserGame ug ON g.id = ug.gameId " +
           "WHERE ug.userId != :userId AND g.id NOT IN (SELECT ug2.gameId FROM UserGame ug2 WHERE ug2.userId = :userId) " +
           "AND (g.genres LIKE %:genre% OR :genre = '') " +
           "GROUP BY g.id " +
           "ORDER BY g.name ASC")
    List<Game> findRecommendedGamesByGenreOrderByName(@Param("userId") String userId, @Param("genre") String genre, Pageable pageable);

    @Query("SELECT g FROM Game g JOIN UserGame ug ON g.id = ug.gameId " +
           "WHERE ug.userId != :userId AND g.id NOT IN (SELECT ug2.gameId FROM UserGame ug2 WHERE ug2.userId = :userId) " +
           "AND (g.genres LIKE %:genre% OR :genre = '') " +
           "GROUP BY g.id " +
           "ORDER BY SUM(COALESCE(ug.minutesPlayed, 0)) DESC")
    List<Game> findRecommendedGamesByGenreOrderByTimePlayed(@Param("userId") String userId, @Param("genre") String genre, Pageable pageable);
}