package com.xbox.xbox.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.xbox.xbox.model.User;

@Repository
public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByXuid(String xuid);
    Optional<User> findBySteamId(String steamId);
}
